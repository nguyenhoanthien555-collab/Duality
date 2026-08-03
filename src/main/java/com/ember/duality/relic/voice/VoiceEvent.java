package com.ember.duality.relic.voice;

import com.ember.duality.relic.DialogueDB;
import net.minecraft.sounds.SoundEvent;

/**
 * A complete voice event definition.
 * Binds a dialogue trigger to its sound, priority, and cooldown category.
 *
 * To add new voice events: register them in VoiceRegistry.
 * To change sounds: update VoiceRegistry mappings.
 * To replace with real voice: swap .ogg files, no code changes needed.
 */
public class VoiceEvent {

    private final DialogueDB.Trigger trigger;
    private final SoundEvent sound;
    private final VoicePriority priority;
    private final VoiceCategory category;

    public VoiceEvent(DialogueDB.Trigger trigger, SoundEvent sound,
                      VoicePriority priority, VoiceCategory category) {
        this.trigger = trigger;
        this.sound = sound;
        this.priority = priority;
        this.category = category;
    }

    public DialogueDB.Trigger getTrigger() { return trigger; }
    public SoundEvent getSound() { return sound; }
    public VoicePriority getPriority() { return priority; }
    public VoiceCategory getCategory() { return category; }
}
