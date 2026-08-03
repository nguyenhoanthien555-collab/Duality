package com.ember.duality.relic.voice;

import com.ember.duality.relic.DialogueDB;
import net.minecraft.sounds.SoundEvent;

/**
 * Voice profile for a specific Relic.
 *
 * Each Relic provides its own profile with:
 * - Sound set (mapping of voice tones to SoundEvents)
 * - Dialogue database
 * - Personality configuration
 *
 * To create a new talking Relic:
 * 1. Create a new VoiceProfile instance
 * 2. Register its sounds in sounds.json + ModSounds
 * 3. Create its DialogueDB
 * 4. Register in VoiceManager
 */
public class VoiceProfile {

    private final String relicId;
    private final String relicName;
    private final float defaultVolume;
    private final float defaultPitch;
    private final long globalCooldownTicks;

    public VoiceProfile(String relicId, String relicName, float defaultVolume,
                        float defaultPitch, long globalCooldownTicks) {
        this.relicId = relicId;
        this.relicName = relicName;
        this.defaultVolume = defaultVolume;
        this.defaultPitch = defaultPitch;
        this.globalCooldownTicks = globalCooldownTicks;
    }

    public String getRelicId() { return relicId; }
    public String getRelicName() { return relicName; }
    public float getDefaultVolume() { return defaultVolume; }
    public float getDefaultPitch() { return defaultPitch; }
    public long getGlobalCooldownTicks() { return globalCooldownTicks; }

    /**
     * Get the VoiceEvent for a trigger from the registry.
     * Override this to provide relic-specific voice mappings.
     */
    public VoiceEvent getVoiceEvent(DialogueDB.Trigger trigger) {
        return VoiceRegistry.get(trigger);
    }

    // ===== DEFAULT PROFILES =====

    /** Default Duality Relic profile — ancient, calm, genderless whisper */
    public static VoiceProfile duality() {
        return new VoiceProfile("duality", "The Call of God",
                0.3F, 1.0F, 400); // 20s global cooldown (per-category cooldowns handle spam prevention)
    }

    /** Template for creating new relic profiles */
    public static VoiceProfile create(String id, String name, float vol, float pitch, long cooldownTicks) {
        return new VoiceProfile(id, name, vol, pitch, cooldownTicks);
    }
}
