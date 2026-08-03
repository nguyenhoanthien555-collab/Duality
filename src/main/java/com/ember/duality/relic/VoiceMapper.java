package com.ember.duality.relic;

import com.ember.duality.relic.voice.VoiceRegistry;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

/**
 * Compatibility layer. Delegates to the new VoiceRegistry.
 * Kept for backward compatibility with existing code.
 *
 * For new code, use VoiceRegistry directly:
 *   VoiceEvent event = VoiceRegistry.get(trigger);
 *   SoundEvent sound = event.getSound();
 */
@Deprecated
public final class VoiceMapper {

    public static SoundEvent getVoice(DialogueDB.Trigger trigger) {
        var event = VoiceRegistry.get(trigger);
        return event != null ? event.getSound() : SoundEvents.AMETHYST_BLOCK_CHIME;
    }
}
