package com.ember.duality.client.sound;

import com.ember.duality.Duality;
import com.ember.duality.sound.SoundContext;
import com.ember.duality.sound.SoundProfile;

import java.util.*;

/**
 * Manages voice line playback with absolute priority.
 *
 * Rules (from 11_SOUND_DESIGN.md §4):
 * - Only one voice line plays at a time.
 * - Voice is NEVER ducked by any other sound.
 * - Voice is NEVER interrupted by music or SFX.
 * - Incoming voice lines queue behind the current one.
 * - Subtitles are rendered for every voice line.
 */
public class VoiceChannel {

    private ManagedSoundInstance currentVoice;
    private final Deque<QueuedVoice> queue = new ArrayDeque<>();
    private final SubtitleRenderer subtitles;
    private static final int MAX_QUEUE = 4;

    public VoiceChannel(SubtitleRenderer subtitles) {
        this.subtitles = subtitles;
    }

    // ===== PLAY =====

    /** Request a voice line. Queues if another voice is playing. */
    public void playVoice(SoundProfile profile, SoundContext context, String dialogueLine) {
        if (currentVoice != null && currentVoice.isActive()) {
            // Queue behind current
            if (queue.size() < MAX_QUEUE) {
                queue.addLast(new QueuedVoice(profile, context, dialogueLine));
                Duality.LOGGER.debug("VoiceChannel: queued {} (queue size={})",
                        profile.getId(), queue.size());
            }
            return;
        }
        doPlay(profile, context, dialogueLine);
    }

    private void doPlay(SoundProfile profile, SoundContext context, String dialogueLine) {
        currentVoice = new ManagedSoundInstance(
                profile, context,
                ManagedSoundInstance.createMinecraftInstance(profile, context));
        currentVoice.start();
        subtitles.show(context, dialogueLine, 80);
        Duality.LOGGER.debug("VoiceChannel: playing {} line={}", profile.getId(), dialogueLine);
    }

    // ===== INTERRUPT =====

    /** Force-stop current voice and clear queue. */
    public void interrupt() {
        if (currentVoice != null && currentVoice.isActive()) {
            currentVoice.stop();
        }
        currentVoice = null;
        queue.clear();
        subtitles.hide();
    }

    /** Clear the voice queue (does not stop current voice). */
    public void clearQueue() {
        queue.clear();
    }

    // ===== TICK =====

    /** Update current voice state and dequeue next if done. */
    public void tick() {
        if (currentVoice != null) {
            currentVoice.tick();
            if (!currentVoice.isActive()) {
                currentVoice = null;
                subtitles.hide();
                // Dequeue next
                QueuedVoice next = queue.pollFirst();
                if (next != null) {
                    doPlay(next.profile, next.context, next.dialogueLine);
                }
            }
        }
    }

    // ===== QUERIES =====

    public boolean isPlaying() { return currentVoice != null && currentVoice.isActive(); }
    public int getQueueSize() { return queue.size(); }

    // ===== INNER TYPE =====

    private record QueuedVoice(SoundProfile profile, SoundContext context, String dialogueLine) {}
}
