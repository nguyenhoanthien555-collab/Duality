package com.ember.duality.relic.voice;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.relic.DialogueDB;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;

import java.util.*;

/**
 * Central orchestrator for the Relic Voice System.
 *
 * Responsibilities:
 * - Voice queue with priority-based interruption
 * - Per-category cooldown management
 * - Voice playback (sound + action bar + particles)
 * - Subtitle synchronization
 *
 * === USAGE (from any event handler) ===
 * VoiceManager.request(player, DialogueDB.Trigger.FIRST_KILL);
 *
 * The manager handles priority, cooldown, queue, and playback automatically.
 * No other code should directly play relic sounds or send whisper packets.
 *
 * === FUTURE RELIC INTEGRATION ===
 * VoiceManager.registerProfile(newRelicProfile, newRelicDialogueDB);
 * Then call VoiceManager.request(player, someTrigger) for the new relic.
 */
public final class VoiceManager {

    // Track what's currently playing per player
    private static final Map<UUID, ActiveVoice> activeVoice = new HashMap<>();
    // Per-category cooldown timestamps (game time)
    private static final Map<UUID, Map<VoiceCategory, Long>> cooldowns = new HashMap<>();
    // Voice queue per player (pending voices waiting to play)
    private static final Map<UUID, Deque<VoiceRequest>> queues = new HashMap<>();
    // Active voice profile per player (relic ID → profile)
    private static final Map<UUID, VoiceProfile> profiles = new HashMap<>();

    private VoiceManager() {}

    // ===== PUBLIC API =====

    /**
     * Request a voice line for a player.
     * Handles priority, cooldown, queue, and playback automatically.
     * Safe to call from any event handler — never blocks, never throws.
     */
    public static void request(ServerPlayer player, DialogueDB.Trigger trigger) {
        request(player, trigger, VoiceProfile.duality());
    }

    /**
     * Request a voice line with a specific profile (for future relics).
     */
    public static void request(ServerPlayer player, DialogueDB.Trigger trigger, VoiceProfile profile) {
        UUID pid = player.getUUID();
        profiles.putIfAbsent(pid, profile);

        VoiceEvent event = profile.getVoiceEvent(trigger);
        if (event == null) return;

        long now = player.level().getGameTime();

        // Check cooldown for this category
        if (isOnCooldown(pid, event.getCategory(), now)) return;

        // Check global cooldown
        ActiveVoice current = activeVoice.get(pid);
        if (current != null && now - current.startedAt < profile.getGlobalCooldownTicks()) return;

        String line = DialogueDB.getRandom(trigger);
        if (line == null) return;

        VoiceRequest request = new VoiceRequest(line, event, now);

        // If nothing playing, play immediately
        if (current == null) {
            playNow(player, request);
            return;
        }

        // If this request has higher priority, interrupt current
        if (event.getPriority().canInterrupt(current.event.getPriority())) {
            playNow(player, request);
            return;
        }

        // Otherwise, queue it (only if queue not full)
        Deque<VoiceRequest> queue = queues.computeIfAbsent(pid, k -> new ArrayDeque<>());
        if (queue.size() < 5) {
            queue.addLast(request);
        }
    }

    /**
     * Call every tick for each player with an active relic.
     * Processes voice queue and handles subtitle timing.
     */
    public static void tick(ServerPlayer player) {
        UUID pid = player.getUUID();
        long now = player.level().getGameTime();

        // Check if current voice is finished (sound duration estimate: 2-3 seconds = 40-60 ticks)
        ActiveVoice current = activeVoice.get(pid);
        if (current != null && now - current.startedAt > 60) {
            activeVoice.remove(pid);
            current = null;
        }

        // If nothing active, play next from queue
        if (current == null) {
            Deque<VoiceRequest> queue = queues.get(pid);
            if (queue != null && !queue.isEmpty()) {
                VoiceRequest next = queue.pollFirst();
                playNow(player, next);
            }
        }
    }

    // ===== INTERNAL =====

    private static void playNow(ServerPlayer player, VoiceRequest request) {
        UUID pid = player.getUUID();
        long now = player.level().getGameTime();

        // Mark category cooldown
        cooldowns.computeIfAbsent(pid, k -> new EnumMap<>(VoiceCategory.class))
                .put(request.event.getCategory(), now);

        // Track active voice
        activeVoice.put(pid, new ActiveVoice(request.event, now));

        // Play sound
        player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                request.event.getSound(), SoundSource.PLAYERS, 0.3F, 1.0F);

        // Send action bar text
        ModNetwork.sendWhisper(player, request.line);

        // Subtle particles
        for (int i = 0; i < 6; i++) {
            double ox = (player.getRandom().nextDouble() - 0.5) * 0.5;
            double oy = player.getRandom().nextDouble() * 1.6;
            double oz = (player.getRandom().nextDouble() - 0.5) * 0.5;
            player.serverLevel().sendParticles(ParticleTypes.END_ROD,
                    player.getX() + ox, player.getY() + oy, player.getZ() + oz,
                    1, 0, 0.01, 0, 0);
        }
    }

    private static boolean isOnCooldown(UUID pid, VoiceCategory category, long now) {
        Map<VoiceCategory, Long> map = cooldowns.get(pid);
        if (map == null) return false;
        Long last = map.get(category);
        if (last == null) return false;
        return (now - last) < category.getCooldownTicks();
    }

    // ===== INNER TYPES =====

    private static class VoiceRequest {
        final String line;
        final VoiceEvent event;
        final long requestedAt;

        VoiceRequest(String line, VoiceEvent event, long requestedAt) {
            this.line = line;
            this.event = event;
            this.requestedAt = requestedAt;
        }
    }

    private static class ActiveVoice {
        final VoiceEvent event;
        final long startedAt;

        ActiveVoice(VoiceEvent event, long startedAt) {
            this.event = event;
            this.startedAt = startedAt;
        }
    }
}
