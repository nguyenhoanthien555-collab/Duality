package com.ember.duality.relic.voice;

import com.ember.duality.relic.DialogueDB;
import com.ember.duality.registry.ModSounds;
import net.minecraft.sounds.SoundEvent;

import java.util.EnumMap;
import java.util.Map;

import static com.ember.duality.relic.DialogueDB.Trigger.*;
import static com.ember.duality.relic.voice.VoicePriority.*;

/**
 * Central registry of ALL voice events in the Duality mod.
 *
 * === HOW TO ADD A NEW VOICE EVENT ===
 * 1. Add dialogue lines to DialogueDB under a Trigger enum value
 * 2. Register the Trigger → VoiceEvent mapping below
 * 3. Add a sound entry to sounds.json (relic_voice_xxx)
 * 4. Register the SoundEvent in ModSounds.java
 *
 * === HOW TO ADD A NEW RELIC ===
 * 1. Create a new DialogueDB for the relic
 * 2. Create a new VoiceRegistry (or extend this one)
 * 3. Create a new VoiceProfile with the relic's sound set
 * 4. Register in VoiceManager with the relic's profile
 *
 * === HOW TO REPLACE WITH REAL VOICE ACTING ===
 * 1. Record .ogg files for each voice category
 * 2. Replace the placeholder files in assets/duality/sounds/
 * 3. No code changes required
 */
public final class VoiceRegistry {

    private static final Map<DialogueDB.Trigger, VoiceEvent> EVENTS = new EnumMap<>(DialogueDB.Trigger.class);

    static {
        // === CRITICAL PRIORITY ===
        register(FIRST_EQUIP, ModSounds.RELIC_VOICE_FIRST.get(), CRITICAL, VoiceCategory.IDLE);
        register(BOSS_ENCOUNTER, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(BOSS_ENCOUNTER_DANGEROUS, ModSounds.RELIC_VOICE_DARK.get(), CRITICAL, VoiceCategory.BOSS);
        register(BALANCE_BREAK, ModSounds.RELIC_VOICE_BREAK.get(), CRITICAL, VoiceCategory.BALANCE);
        register(EQUINOX_SLASH, ModSounds.RELIC_VOICE_BREAK.get(), CRITICAL, VoiceCategory.COMBAT);
        register(PLAYER_DEATH_FIRST, ModSounds.RELIC_VOICE_DEATH.get(), CRITICAL, VoiceCategory.COMBAT);
        register(PLAYER_DEATH_SECOND, ModSounds.RELIC_VOICE_DEATH.get(), CRITICAL, VoiceCategory.COMBAT);
        register(PLAYER_DEATH_THIRD, ModSounds.RELIC_VOICE_DEATH.get(), CRITICAL, VoiceCategory.COMBAT);
        register(PLAYER_DEATH_MANY, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.COMBAT);

        // === HIGH PRIORITY ===
        register(FIRST_BOSS_KILL_EASY, ModSounds.RELIC_VOICE_VICTORY.get(), HIGH, VoiceCategory.BOSS);
        register(FIRST_BOSS_KILL_HARD, ModSounds.RELIC_VOICE_VICTORY.get(), HIGH, VoiceCategory.BOSS);
        register(BOSS_KILL_EASY, ModSounds.RELIC_VOICE_WARM.get(), HIGH, VoiceCategory.BOSS);
        register(BOSS_KILL_HARD, ModSounds.RELIC_VOICE_VICTORY.get(), HIGH, VoiceCategory.BOSS);
        register(BOSS_KILL_EXTREME, ModSounds.RELIC_VOICE_BREAK.get(), HIGH, VoiceCategory.BOSS);
        register(PERFECT_BALANCE_FIRST, ModSounds.RELIC_VOICE_LIGHT.get(), HIGH, VoiceCategory.BALANCE);
        register(PERFECT_BALANCE_REPEAT, ModSounds.RELIC_VOICE_WARM.get(), HIGH, VoiceCategory.BALANCE);
        register(OVERLOAD_LIGHT, ModSounds.RELIC_VOICE_OVERLOAD.get(), HIGH, VoiceCategory.BALANCE);
        register(OVERLOAD_DARK, ModSounds.RELIC_VOICE_OVERLOAD.get(), HIGH, VoiceCategory.BALANCE);
        register(BALANCE_EXTREME_100, ModSounds.RELIC_VOICE_OVERLOAD.get(), HIGH, VoiceCategory.BALANCE);
        register(BALANCE_EXTREME_SUSTAINED, ModSounds.RELIC_VOICE_ANCIENT.get(), HIGH, VoiceCategory.BALANCE);
        register(BALANCE_SUBTLE_WARNING, ModSounds.RELIC_VOICE_CURIOUS.get(), MEDIUM, VoiceCategory.BALANCE);
        register(BALANCE_RECOVERY, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.BALANCE);
        register(BALANCE_EQUILIBRIUM, ModSounds.RELIC_VOICE_LIGHT.get(), MEDIUM, VoiceCategory.BALANCE);
        register(AFFINITY_100, ModSounds.RELIC_VOICE_BREAK.get(), HIGH, VoiceCategory.AFFINITY);

        // === MEDIUM PRIORITY ===
        register(FIRST_EQUIP_DELAYED, ModSounds.RELIC_VOICE_CURIOUS.get(), MEDIUM, VoiceCategory.IDLE);
        register(FIRST_KILL, ModSounds.RELIC_VOICE_CURIOUS.get(), MEDIUM, VoiceCategory.COMBAT);
        register(ENTER_NETHER, ModSounds.RELIC_VOICE_DARK.get(), MEDIUM, VoiceCategory.EXPLORATION);
        register(ENTER_END, ModSounds.RELIC_VOICE_ANCIENT.get(), MEDIUM, VoiceCategory.EXPLORATION);
        register(DIMENSION_RETURN, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.EXPLORATION);
        register(AFFINITY_50, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(AFFINITY_75, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(IMPROVEMENT, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        // === RELIC MEMORY REVELATIONS (C2) ===
        // The affinity-milestone slot exactly — MEDIUM + AFFINITY + the warm voice, the same
        // registration as AFFINITY_50/75. MEDIUM cannot interrupt anything above it, so a
        // memory never displaces a boss line, a death line or a first-time event (doc 03 §10.1:
        // the Relic is a witness, not the protagonist); it queues behind them or waits for a
        // quieter tick. RelicMemoryWhisper owns the firing discipline.
        register(RELIC_MEMORY_AFFINITY_40, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_AFFINITY_60, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_AFFINITY_80, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_NETHER, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_BOSS_EASY, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_BOSS_HARD, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(RELIC_MEMORY_BOSS_EXTREME, ModSounds.RELIC_VOICE_WARM.get(), MEDIUM, VoiceCategory.AFFINITY);
        register(COMBO_LARGE, ModSounds.RELIC_VOICE_VICTORY.get(), MEDIUM, VoiceCategory.COMBAT);
        register(KILL_STREAK, ModSounds.RELIC_VOICE_DARK.get(), MEDIUM, VoiceCategory.COMBAT);
        register(THUNDERSTORM_FIRST, ModSounds.RELIC_VOICE_DARK.get(), MEDIUM, VoiceCategory.EXPLORATION);
        register(LOW_HEALTH, ModSounds.RELIC_VOICE_DARK.get(), MEDIUM, VoiceCategory.COMBAT);

        // === LOW PRIORITY ===
        register(EXPLORATION, ModSounds.RELIC_VOICE_ANCIENT.get(), LOW, VoiceCategory.EXPLORATION);
        register(SUNRISE_FIRST, ModSounds.RELIC_VOICE_LIGHT.get(), LOW, VoiceCategory.EXPLORATION);
        register(PLAYER_AFK, ModSounds.RELIC_VOICE_CURIOUS.get(), LOW, VoiceCategory.IDLE);
        register(LONG_SESSION, ModSounds.RELIC_VOICE_CURIOUS.get(), LOW, VoiceCategory.IDLE);
        register(AFFINITY_25, ModSounds.RELIC_VOICE_CURIOUS.get(), LOW, VoiceCategory.AFFINITY);
        register(EQUIP_ECLIPSE_BLADE, ModSounds.RELIC_VOICE_CURIOUS.get(), LOW, VoiceCategory.COMBAT);
        register(SILENCE, ModSounds.RELIC_VOICE_ANCIENT.get(), LOW, VoiceCategory.IDLE);

        // === THE ARBITER ENCOUNTER (doc 09 §9.1) ===
        // All CRITICAL / BOSS: the most narratively significant lines in the game interrupt
        // whatever else the Relic is saying (doc 09 §17.3 — silence here would be a betrayal).
        // Sounds reuse the placeholder set like every other trigger; the real VO slots in later
        // without code changes.
        register(ARBITER_APPROACH, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_SIGHT, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_PHASE_AWAKENING, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_PHASE_RECKONING, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_PHASE_SHATTERING, ModSounds.RELIC_VOICE_ANCIENT.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_BREAK, ModSounds.RELIC_VOICE_BREAK.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_DEATH, ModSounds.RELIC_VOICE_DEATH.get(), CRITICAL, VoiceCategory.BOSS);
        register(ARBITER_AFTERMATH, ModSounds.RELIC_VOICE_WARM.get(), CRITICAL, VoiceCategory.BOSS);
        // §13.3's remembrance reflection — the same grief-tinged warmth as the aftermath beat.
        register(ARBITER_REMEMBRANCE, ModSounds.RELIC_VOICE_WARM.get(), CRITICAL, VoiceCategory.BOSS);
    }

    private static void register(DialogueDB.Trigger trigger, SoundEvent sound,
                                  VoicePriority priority, VoiceCategory category) {
        EVENTS.put(trigger, new VoiceEvent(trigger, sound, priority, category));
    }

    /** Get the VoiceEvent for a trigger, or null if not registered */
    public static VoiceEvent get(DialogueDB.Trigger trigger) {
        return EVENTS.get(trigger);
    }

    /** Check if a trigger has a registered voice event */
    public static boolean has(DialogueDB.Trigger trigger) {
        return EVENTS.containsKey(trigger);
    }

    /** Total number of registered voice events */
    public static int size() {
        return EVENTS.size();
    }
}
