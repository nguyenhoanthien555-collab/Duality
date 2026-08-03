# Duality Mod — Development Status
## Last Updated: 2026-07-31

---

## COMPLETED SYSTEMS

### 1. Core Relic System
- [x] The Call of God (Curios relic, permanent equip, persists through death)
- [x] Holy/Unholy state switching (TAB hold 1s)
- [x] State-dependent passives:
  - Holy: Divine Smite (3-hit burst), Sacred Ground (stand-still heal zone), Divine Presence (regen aura)
  - Unholy: Corrupted Power (scaling dmg), Shadow Veil (speed boost), Corruption Mark (3-stack AoE), Soul Eater (kill heal + buffs)

### 2. Soul Corruption (0-100)
- [x] Builds in Unholy, decays in Holy
- [x] Damage per corruption point
- [x] Reduced healing at high corruption
- [x] HUD: corruption % display

### 3. Eclipse Blade
- [x] Mark system (Holy ☀ / Unholy ☾, up to 5 per target, biased by state)
- [x] Eclipse Burst (right-click detonate, full alignment = 2x damage)
- [x] Passives: Corrupted Edge, Soul Harvest, Eclipse Presence
- [x] HUD: mark symbols + READY indicator

### 4. Mob Rarity System
- [x] 6 tiers: Common → Godlike (with configurable weights)
- [x] Stat multipliers (HP, DMG, Speed, Scale, KB Resist)
- [x] Visual particles per tier (6 levels)
- [x] Global notifications for Legendary/Godlike spawns
- [x] Persistent NBT (never re-rolls)

### 5. Balance Gauge (-100 to +100)
- [x] State-dependent drift (Holy → Light, Unholy → Dark)
- [x] Drift disabled in Perfect Balance zone (-10 to +10)
- [x] Perfect Balance buffs: +10% speed, +10% atk speed, +5% dmg
- [x] Overload at ±90: ±25% dmg scaling, speed penalty
- [x] Balance Break: 8s perfect balance in combat → 3s break window
- [x] Equinox Slash (R key): massive AoE, consumes gauge, 45s cooldown
- [x] Custom HUD: top-center bar (120x5px), smooth animation, glow/pulse/break effects

### 6. Relic Personality System
- [x] ~200 dialogue lines across 33 triggers
- [x] Event-driven detection (death, kill, boss, explore, affinity, etc.)
- [x] Action bar delivery with particles
- [x] Per-category cooldowns (combat 75s, exploration 150s, boss 100s, etc.)
- [x] Priority system (CRITICAL > HIGH > MEDIUM > LOW) with interruption
- [x] Voice queue (max 5 pending)
- [x] Voice framework: VoiceRegistry, VoiceManager, VoiceProfile, VoicePriority, VoiceCategory
- [x] Memory tracking: death count, boss kills, total kills, perfect/break counts
- [x] Affinity calculation + milestones (25%, 50%, 75%, 100%)
- [x] Guide book entry: "The Relic's Voice" + "The Voice Framework"

### 7. Items & Crafting
- [x] 6 items: The Call of God, Eclipse Blade, Eclipse Smithing Template, Light Piece, Dark Piece, Greater Essence
- [x] Creative tab with all items
- [x] 3 recipes: Greater Essence (shapeless), Eclipse Blade (smithing), Duality Guide (auto-given)
- [x] 14 loot modifiers (all chest types, both pieces everywhere)

### 8. Guide Book (Patchouli)
- [x] Auto-given on first world join
- [x] 5 categories: Getting Started, Mechanics, Items, Rarity, Voice Framework
- [x] 14 entries covering all mechanics
- [x] Custom model + texture

### 9. Textures
- [x] The Call of God: animated orb with pulsing glow (8 frames)
- [x] Duality Guide Book: purple/gold themed book cover
- [x] All item textures

---

## PENDING / INCOMPLETE

### Voice System — NEEDS .OGG FILES
**Status: Code complete, sounds pending**

The voice system is fully coded. All 11 voice sound events are registered.
To activate real voices, add .ogg files to:
```
src/main/resources/assets/duality/sounds/relic/
  voice_first.ogg       (equip: "...")
  voice_curious.ogg     (curious: "Interesting.", affinity 25%)
  voice_ancient.ogg     (ancient: "This place remembers.", End)
  voice_warm.ogg        (warm: "You have grown.", affinity 50-75%)
  voice_dark.ogg        (dark: "The Darkness consumes.", Nether, storm)
  voice_light.ogg       (light: "Balance.", sunrise)
  voice_break.ogg       (break: "The two become one.", Equinox)
  voice_death.ogg       (death: "Stand.", "Again.")
  voice_victory.ogg     (victory: "Well done.", boss kills)
  voice_overload.ogg    (overload: "Too much Light.", warnings)
```

**Fallback sounds play right now:** Each voice event has vanilla note_block/amethyst/bell sounds as fallback at very low volume. If you don't hear them, check:
- Sound volume in Minecraft settings
- Master volume / Voice & Speech volume
- The sound system uses SoundSource.PLAYERS category

**Debug voice without .ogg files:**
Look for action bar text (gray italic) — that's the dialogue working.
If text appears but no sound, the fallback vanilla sounds might be too quiet.
Try increasing the volume values in sounds.json from 0.04-0.1 to 0.15-0.25 for louder fallbacks.

### Balance Gauge — Edge Cases
- Player dies during Balance Break: handled
- Player switches dimension during overload: handled
- Dual-wielding: not tested
- Gamemode change: not tested
- Spectator: not tested

### Equinox Slash — Visual Polish
- Current: functional AoE + particles
- Could improve: screen shake, custom particle ring, afterimage effect

### Mob Rarity — Boss Integration
- Current: bosses excluded from rarity system
- Could add: boss-specific rarity tiers, unique boss modifiers

### Multiplayer — Not Extensively Tested
- Balance sync: coded (every 10 ticks combat, 40 ticks idle)
- Voice: personal (only owner hears)
- Death/respawn: balance + memories survive via NBT
- Dimension travel: handled

### Mod Compatibility
- Curios: required, tested
- Patchouli: optional, tested
- Other mods: not tested

---

## KNOWN ISSUES

1. Voice fallback sounds may be too quiet to hear
2. Some vanilla sound paths in sounds.json may not exist in all Minecraft 1.20.1 versions
3. Equinox Slash keybind (R) may conflict with other mods (remappable in settings)
4. Balance bar may lag slightly behind actual value when LERP speed is too slow
5. Relic dialogue cooldown categories may need tuning after playtesting

---

## FUTURE IDEAS

### Short-term
- [ ] Record / TTS voice lines for all 11 voice categories
- [ ] Add screen shake to Equinox Slash
- [ ] Balance bar: add sound effect when crossing center
- [ ] More dialogue lines for existing triggers
- [ ] Vietnamese language support (vi_vn) for guide book + dialogue

### Medium-term
- [ ] Threat Framework (boss difficulty scaling)
- [ ] Living Codex (progressive lore unlocking)
- [ ] World Events (relic influences environment)
- [ ] Presence System (relic affects nearby entities)
- [ ] Dual Relic dual-wielding support
- [ ] Rebindable Equinox Slash key with conflict detection

### Long-term
- [ ] New Relic(s) with unique mechanics
- [ ] Voice Pack system: Ancient / Male / Female / Japanese / Custom
- [ ] Adaptive Boss AI
- [ ] Affinity skill tree
- [ ] Relic evolution / awakening system

---

## FILE STRUCTURE (for reference)

```
src/main/java/com/ember/duality/
├── Duality.java                          # Main mod class
├── capability/
│   ├── PlayerDualityData.java            # Interface (all player state)
│   ├── PlayerDualityDataImpl.java        # Implementation
│   ├── PlayerDualityDataProvider.java    # NBT serialization
│   └── DualityCapability.java           # Tick + event handlers
├── balance/
│   ├── BalanceZone.java                  # Enum (5 zones)
│   └── BalanceManager.java              # Core balance logic
├── relic/
│   ├── DialogueDB.java                   # ~200 dialogue lines
│   ├── RelicWhisper.java                # Event-driven trigger detection
│   ├── VoiceMapper.java                  # Deprecated compat layer
│   └── voice/                            # Voice framework
│       ├── VoicePriority.java            # CRITICAL/HIGH/MEDIUM/LOW
│       ├── VoiceCategory.java            # COMBAT/EXPLORATION/BOSS/IDLE/AFFINITY/BALANCE
│       ├── VoiceEvent.java               # Trigger → Sound + Priority + Category
│       ├── VoiceRegistry.java            # Central registry (37 events)
│       ├── VoiceManager.java             # Queue, priority, cooldown, playback
│       └── VoiceProfile.java             # Per-relic configuration
├── client/hud/
│   ├── BalanceClientData.java            # Client-side balance state
│   ├── BalanceGaugeHudOverlay.java       # Balance bar (top-center, 120x5)
│   ├── BladeMarksClientData.java         # Eclipse Blade marks
│   ├── DualityHudOverlay.java            # State icon + corruption %
│   └── EclipseBladeHudOverlay.java       # Mark symbols + READY
├── client/particle/
│   └── BalanceParticleHandler.java       # Client-side particles per zone
├── network/
│   ├── ModNetwork.java                   # Channel + 8 packets
│   ├── SyncBalancePacket.java            # Balance S2C
│   ├── EquinoxSlashPacket.java           # Equinox C2S
│   ├── BalanceBreakEffectPacket.java     # Break effect S2C
│   └── RelicWhisperPacket.java           # Action bar + particles S2C
├── mob/rarity/
│   ├── MobRarity.java                    # 6-tier enum
│   ├── MobRarityApplier.java             # Attribute modifiers
│   ├── MobRarityEvents.java              # Spawn/join/tick/death
│   ├── MobRarityManager.java             # NBT persistence
│   └── MobRarityRenderer.java            # Tier particles
└── registry/
    ├── ModItems.java                      # 6 items
    ├── ModSounds.java                     # 16 sounds (5 combat + 11 voice)
    ├── ModCreativeTab.java               # Creative tab
    └── DualityConfig.java                # 33 config values
```
