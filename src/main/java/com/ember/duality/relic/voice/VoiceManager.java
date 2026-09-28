package com.ember.duality.relic.voice;

import com.ember.duality.Duality;
import com.ember.duality.network.ModNetwork;
import com.ember.duality.relic.DialogueDB;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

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
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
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
     *
     * @return whether the line was spoken or queued; {@code false} means the request was
     *         silently refused (unknown trigger, category cooldown, an active voice inside the
     *         global cooldown), and — for callers that consume something to speak — the caller
     *         should keep what it had rather than drop it.
     */
    public static boolean request(ServerPlayer player, DialogueDB.Trigger trigger) {
        return request(player, trigger, VoiceProfile.duality());
    }

    /**
     * Request a voice line with a specific profile (for future relics).
     */
    public static boolean request(ServerPlayer player, DialogueDB.Trigger trigger, VoiceProfile profile) {
        UUID pid = player.getUUID();
        profiles.putIfAbsent(pid, profile);

        VoiceEvent event = profile.getVoiceEvent(trigger);
        if (event == null) return false;

        long now = player.level().getGameTime();

        // Check cooldown for this category
        if (isOnCooldown(pid, event.getCategory(), now)) return false;

        // Check global cooldown
        ActiveVoice current = activeVoice.get(pid);
        if (current != null && now - current.startedAt < profile.getGlobalCooldownTicks()) return false;

        String line = DialogueDB.getRandom(trigger);
        if (line == null) return false;

        VoiceRequest request = new VoiceRequest(line, event, now);

        // If nothing playing, play immediately
        if (current == null) {
            playNow(player, request);
            return true;
        }

        // If this request has higher priority, interrupt current
        if (event.getPriority().canInterrupt(current.event.getPriority())) {
            playNow(player, request);
            return true;
        }

        // Otherwise, queue it (only if queue not full)
        Deque<VoiceRequest> queue = queues.computeIfAbsent(pid, k -> new ArrayDeque<>());
        if (queue.size() < 5) {
            queue.addLast(request);
            return true;
        }
        return false;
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

    /**
     * Drops a player's session state when they leave. A whisper queued before a logout is not owed to
     * whoever logs back in hours later — {@link #tick} never checks a request's age, so without this
     * the stale queue played on relogin. The cooldown map is deliberately kept: it is keyed on game
     * time, so it already survives relogin coherently, and clearing it would let a player reset voice
     * cooldowns by relogging.
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        activeVoice.remove(pid);
        queues.remove(pid);
        profiles.remove(pid);
    }

    /**
     * Server stop is the one moment it is right to drop the cooldowns too. Logout deliberately keeps them
     * (see {@link #onPlayerLoggedOut}) so a same-world relog cannot reset voice pacing — but the cooldown
     * stamps are absolute game time, and in single-player this static map outlives the world in the shared
     * JVM. Carried into a different world loaded after a quit-to-title, a stamp from the old world's higher
     * game time reads as "still cooling down" until the new world's clock passes it, silencing the relic for
     * up to the full stale interval. Server stop is not a relog — you cannot rejoin the same world without it
     * — so wiping here fixes the cross-world silence without touching the relog contract the tests pin.
     */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        activeVoice.clear();
        cooldowns.clear();
        queues.clear();
        profiles.clear();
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
