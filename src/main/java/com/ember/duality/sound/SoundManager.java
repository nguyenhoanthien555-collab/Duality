package com.ember.duality.sound;

import com.ember.duality.Duality;
import com.ember.duality.boss.BossEvents;
import com.ember.duality.codex.CodexEvents;
import com.ember.duality.combat.CombatEvents;
import com.ember.duality.encounter.EncounterEvents;
import com.ember.duality.loot.LootEvents;
import com.ember.duality.presence.PresenceEvents;
import com.ember.duality.worldevent.WorldEventEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Single authority for sound orchestration.
 *
 * Responsibilities:
 * - Playing sounds with priority resolution
 * - Stopping and interrupting sounds
 * - Crossfading between music tracks
 * - Ducking lower-priority audio when higher-priority plays
 * - Cooldown enforcement per profile
 * - Publishing SoundEvents for client-side playback
 *
 * Does NOT: call Minecraft's sound engine, load audio files,
 * or play sounds directly. This is an orchestration layer.
 * Client-side handlers subscribe to SoundEvents and do the
 * actual Minecraft sound API calls.
 *
 * === DESIGN BIBLE REFERENCE ===
 * 11_SOUND_DESIGN.md §2 — Dynamic Mixing
 * 01_CORE_FRAMEWORK.md §5-6 — Event-Driven Architecture
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class SoundManager {

    /** Currently playing sounds: profile ID → active instance. */
    static final Map<ResourceLocation, ActiveSound> playing = new ConcurrentHashMap<>();

    /** Cooldown timestamps: profile ID → tick when cooldown ends. */
    static final Map<ResourceLocation, Long> cooldowns = new ConcurrentHashMap<>();

    /** Current music track, if any. */
    static volatile ActiveSound currentMusic;

    /** Pending music crossfade target. */
    static volatile SoundProfile pendingMusic;

    private SoundManager() {}

    // ===== PLAY =====

    /** Request a sound. Resolves priority, cooldown, and ducking. Fires events. */
    public static boolean play(SoundProfile profile, SoundContext context) {
        // Cooldown check — use approximate game ticks
        long now = System.currentTimeMillis() / 50;
        Long cooldownEnd = cooldowns.get(profile.getId());
        if (cooldownEnd != null && now < cooldownEnd) {
            return false;
        }

        // Priority check — interrupt lower-priority sounds in the same category
        ActiveSound existing = playing.get(profile.getId());
        if (existing != null && !profile.isInterruptible()) {
            return false; // Already playing and not interruptible
        }

        // Fire request event (cancellable)
        SoundEvents.SoundRequested request = new SoundEvents.SoundRequested(profile, context);
        MinecraftForge.EVENT_BUS.post(request);
        if (request.isCanceled()) return false;

        // Duck lower-priority sounds
        for (ActiveSound as : playing.values()) {
            if (profile.getPriority().ducks(as.profile.getPriority())) {
                MinecraftForge.EVENT_BUS.post(
                        new SoundEvents.SoundInterrupted(as.profile, profile, context));
            }
        }

        // Register as playing
        ActiveSound as = new ActiveSound(profile, context, now);
        playing.put(profile.getId(), as);

        // Set cooldown
        if (profile.getCooldownTicks() > 0) {
            cooldowns.put(profile.getId(), now + profile.getCooldownTicks());
        }

        // Track music separately
        if (profile.getCategory() == SoundCategory.MUSIC) {
            currentMusic = as;
        }

        MinecraftForge.EVENT_BUS.post(new SoundEvents.SoundStarted(profile, context));
        Duality.LOGGER.debug("Sound played: {} cat={} pri={}", profile.getId(),
                profile.getCategory(), profile.getPriority());
        return true;
    }

    // ===== STOP =====

    /** Stop a specific sound by profile ID. */
    public static void stop(ResourceLocation soundId, String reason) {
        ActiveSound as = playing.remove(soundId);
        if (as != null) {
            if (currentMusic != null && currentMusic.profile.getId().equals(soundId)) {
                currentMusic = null;
            }
            MinecraftForge.EVENT_BUS.post(
                    new SoundEvents.SoundStopped(as.profile, as.context, reason));
        }
    }

    /** Stop all sounds in a category. */
    public static void stopCategory(SoundCategory category, String reason) {
        List<ResourceLocation> toRemove = new ArrayList<>();
        for (Map.Entry<ResourceLocation, ActiveSound> entry : playing.entrySet()) {
            if (entry.getValue().profile.getCategory() == category) {
                toRemove.add(entry.getKey());
            }
        }
        for (ResourceLocation id : toRemove) {
            stop(id, reason);
        }
    }

    /** Stop all sounds. */
    public static void stopAll(String reason) {
        for (ResourceLocation id : new ArrayList<>(playing.keySet())) {
            stop(id, reason);
        }
        currentMusic = null;
    }

    // ===== CROSSFADE =====

    /** Crossfade to a new music track. */
    public static void crossfade(SoundProfile toTrack, SoundContext context) {
        SoundProfile fromTrack = currentMusic != null ? currentMusic.profile : null;

        if (fromTrack != null) {
            // Begin fade-out on current track
            MinecraftForge.EVENT_BUS.post(
                    new SoundEvents.MusicTransition(fromTrack, toTrack, context));
            stop(fromTrack.getId(), "crossfade-out");
        }

        play(toTrack, context);
        Duality.LOGGER.debug("Music crossfade: {} → {}", fromTrack, toTrack.getId());
    }

    // ===== QUERIES =====

    /** Returns true if the given sound is currently playing. */
    public static boolean isPlaying(ResourceLocation soundId) {
        return playing.containsKey(soundId);
    }

    /** Returns true if any sound in the given category is playing. */
    public static boolean isCategoryPlaying(SoundCategory category) {
        return playing.values().stream()
                .anyMatch(as -> as.profile.getCategory() == category);
    }

    /** Returns the current music profile, or null. */
    public static SoundProfile getCurrentMusic() {
        return currentMusic != null ? currentMusic.profile : null;
    }

    // ===== AUTO-INTEGRATION WITH GAMEPLAY EVENTS =====

    /** Boss spawn → boss music. */
    @SubscribeEvent
    public static void onBossSpawned(BossEvents.BossSpawned event) {
        SoundProfile music = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, "boss");
        if (music != null) {
            SoundContext ctx = SoundContext.builder()
                    .boss(event.getContext())
                    .position(event.getContext().getPosition())
                    .build();
            crossfade(music, ctx);
        }
    }

    /** Boss phase change → music shift. */
    @SubscribeEvent
    public static void onBossPhaseChanged(BossEvents.BossPhaseChanged event) {
        String phaseKey = "boss_phase_" + event.getNewPhase().getPath();
        SoundProfile phaseMusic = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, phaseKey);
        if (phaseMusic != null) {
            SoundContext ctx = SoundContext.builder().boss(event.getContext()).build();
            crossfade(phaseMusic, ctx);
        }
    }

    /** Boss enraged → intensify music. */
    @SubscribeEvent
    public static void onBossEnraged(BossEvents.BossEnraged event) {
        SoundProfile enrageMusic = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, "enraged");
        if (enrageMusic != null) {
            SoundContext ctx = SoundContext.builder().boss(event.getContext()).build();
            crossfade(enrageMusic, ctx);
        }
    }

    /** Boss defeated → victory stinger. */
    @SubscribeEvent
    public static void onBossDefeated(BossEvents.BossDefeated event) {
        SoundProfile victory = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, "victory");
        if (victory != null) {
            SoundContext ctx = SoundContext.builder().boss(event.getContext()).build();
            crossfade(victory, ctx);
        }
    }

    /** Encounter started → combat music. */
    @SubscribeEvent
    public static void onEncounterStarted(EncounterEvents.Started event) {
        SoundProfile combat = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, "combat");
        if (combat != null) {
            SoundContext ctx = SoundContext.builder()
                    .encounter(event.getContext())
                    .position(event.getContext().getOrigin())
                    .build();
            crossfade(combat, ctx);
        }
    }

    /** Encounter ended → return to ambient. */
    @SubscribeEvent
    public static void onEncounterEnded(EncounterEvents.Ended event) {
        SoundProfile ambient = SoundRegistry.findByCategoryAndTag(SoundCategory.MUSIC, "ambient");
        if (ambient != null) {
            SoundContext ctx = SoundContext.builder()
                    .encounter(event.getContext())
                    .build();
            crossfade(ambient, ctx);
        }
    }

    /** Presence created → ambient layer shift. */
    @SubscribeEvent
    public static void onPresenceCreated(PresenceEvents.Created event) {
        if (event.getContext().getLevel().ordinal() < 2) return;
        SoundProfile ambient = SoundRegistry.findByCategoryAndTag(SoundCategory.AMBIENT, "presence");
        if (ambient != null) {
            SoundContext ctx = SoundContext.builder()
                    .position(event.getContext().getOrigin())
                    .presenceLevel(new ResourceLocation("duality",
                            event.getContext().getLevel().name().toLowerCase()))
                    .build();
            play(ambient, ctx);
        }
    }

    /** Combat decision chosen → attack sound. */
    @SubscribeEvent
    public static void onDecisionChosen(CombatEvents.DecisionChosen event) {
        SoundProfile attackSound = SoundRegistry.findByCategoryAndTag(
                SoundCategory.COMBAT, event.getDecision().getDecisionType().getPath());
        if (attackSound != null) {
            SoundContext ctx = SoundContext.builder()
                    .combatProfile(event.getProfile())
                    .build();
            play(attackSound, ctx);
        }
    }

    /** Loot generated → reward stinger. */
    @SubscribeEvent
    public static void onLootGenerated(LootEvents.LootGenerated event) {
        SoundProfile reward = SoundRegistry.findByCategoryAndTag(SoundCategory.UI, "loot");
        if (reward != null) {
            play(reward, SoundContext.builder()
                    .putMetadata("loot_id", event.getLootResult().getDefinition().getLootId().toString())
                    .build());
        }
    }

    /** Codex discovery → discovery chime. */
    @SubscribeEvent
    public static void onDiscoveryUnlocked(CodexEvents.DiscoveryUnlocked event) {
        SoundProfile chime = SoundRegistry.findByCategoryAndTag(SoundCategory.UI, "codex_discovery");
        if (chime != null) {
            play(chime, SoundContext.builder()
                    .putMetadata("entry_id", event.getEntry().getEntryId())
                    .build());
        }
    }

    /** World event started → world ambience. */
    @SubscribeEvent
    public static void onWorldEventStarted(WorldEventEvents.Started event) {
        SoundProfile ambient = SoundRegistry.findByCategoryAndTag(SoundCategory.WORLD, "event");
        if (ambient != null) {
            SoundContext ctx = SoundContext.builder()
                    .worldEvent(event.getContext().getEventType())
                    .position(event.getContext().getCenter())
                    .build();
            play(ambient, ctx);
        }
    }

    /** World event ended → fade world ambience. */
    @SubscribeEvent
    public static void onWorldEventEnded(WorldEventEvents.Ended event) {
        stopCategory(SoundCategory.WORLD, "world_event_ended");
    }

    // ===== CLEANUP =====

    /** Stop all sounds on server stop. */
    @SubscribeEvent
    public static void onServerStop(ServerStoppedEvent event) {
        stopAll("Server stopping");
        cooldowns.clear();
    }

    // ===== INNER TYPE =====

    static class ActiveSound {
        final SoundProfile profile;
        final SoundContext context;
        final long startedAt;

        ActiveSound(SoundProfile profile, SoundContext context, long startedAt) {
            this.profile = profile;
            this.context = context;
            this.startedAt = startedAt;
        }
    }
}
