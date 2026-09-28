package com.ember.duality.resonance;

import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Detects equipment resonance sets by polling Curios inventory.
 * Fires ResonanceActivated/ResonanceDeactivated events.
 * Polling is handled by CuriosPoller — this class does NOT subscribe to tick events.
 */
public final class ResonanceManager {

    /** Player UUID → set of currently active resonance IDs. */
    private static final Map<UUID, Set<ResourceLocation>> activeResonances = new ConcurrentHashMap<>();

    /** Player UUID → set of resonance IDs the player has ever unlocked. */
    private static final Map<UUID, Set<ResourceLocation>> unlockedResonances = new ConcurrentHashMap<>();

    private ResonanceManager() {}

    /** Called by CuriosPoller with pre-scanned equipped items. */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();
        Set<ResourceLocation> previous = activeResonances.getOrDefault(pid, Collections.emptySet());
        Set<ResourceLocation> current = new HashSet<>();
        for (ResonanceProfile profile : ResonanceRegistry.getAll()) {
            if (profile.matches(equipped)) {
                current.add(profile.getResonanceId());
                if (!previous.contains(profile.getResonanceId())) {
                    MinecraftForge.EVENT_BUS.post(new ResonanceEvents.ResonanceActivated(pid, profile));
                    unlockedResonances.computeIfAbsent(pid, k -> new HashSet<>()).add(profile.getResonanceId());
                    Duality.LOGGER.info("Resonance ACTIVATED: {} for player {} (items: {})",
                            profile.getDisplayName(), pid.toString().substring(0, 8), equipped);
                }
            }
        }
        for (ResourceLocation id : previous) {
            if (!current.contains(id)) {
                ResonanceProfile profile = ResonanceRegistry.get(id);
                if (profile != null) {
                    MinecraftForge.EVENT_BUS.post(new ResonanceEvents.ResonanceDeactivated(pid, profile));
                    Duality.LOGGER.info("Resonance DEACTIVATED: {} for player {}",
                            profile.getDisplayName(), pid.toString().substring(0, 8));
                }
            }
        }
        activeResonances.put(pid, current);
    }

    // ===== QUERIES =====

    public static Set<ResourceLocation> getActive(UUID pid) {
        return activeResonances.getOrDefault(pid, Collections.emptySet());
    }

    public static Set<ResourceLocation> getUnlocked(UUID pid) {
        return unlockedResonances.getOrDefault(pid, Collections.emptySet());
    }

    public static boolean hasUnlocked(UUID pid, ResourceLocation resonanceId) {
        return getUnlocked(pid).contains(resonanceId);
    }

    // ===== LIFECYCLE =====

    /**
     * Drops a logging-out player's live active set so a rejoin re-fires activation from a clean slate.
     *
     * <p>Only {@code activeResonances} is cleared, not {@code unlockedResonances}: the active set is the
     * per-poll {@code previous} used to diff activate/deactivate (line 29), and if it survived a logout the
     * first poll after rejoin would see {@code previous.contains(id)} already true and never re-post
     * {@link ResonanceEvents.ResonanceActivated} — so {@link ResonanceBonuses} would never re-apply the set's
     * attribute modifiers. The modifiers themselves are permanent (persisted in the player's NBT) and are
     * re-applied idempotently by the re-fire (removeModifier-then-add), so no double-stack results.
     */
    public static void clearPlayer(UUID pid) {
        activeResonances.remove(pid);
    }

    /**
     * Clears all resonance state on server stop — the static-map lifecycle contract these maps were missing.
     *
     * <p>Both maps are {@code static}, so without this they outlive the integrated server: single-player
     * quit-to-title then loading a <em>different</em> world would carry a stale {@code activeResonances} entry
     * into the new world, and the first poll there would suppress the activation of a set the player is
     * genuinely wearing. Mirrors {@code CombatManager.onServerStop}.
     */
    public static void clearAll() {
        activeResonances.clear();
        unlockedResonances.clear();
    }

    /** The static-state lifecycle hooks: logout prunes the leaving player, server stop wipes both maps. */
    @Mod.EventBusSubscriber(modid = Duality.MOD_ID)
    public static final class Lifecycle {
        @SubscribeEvent
        public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
            clearPlayer(event.getEntity().getUUID());
        }

        @SubscribeEvent
        public static void onServerStop(ServerStoppedEvent event) {
            clearAll();
        }
    }

    // ===== DEFAULT PROFILES =====
    //
    // The bonus-effect strings below are the declared summary of each set. They are kept literally in step
    // with what ResonanceBonuses applies on activation, because they used to describe a different feature
    // entirely -- Divine Covenant declared "Divine Smite +20%" and granted attack damage and health, and
    // Dragon Ascension declared an experience bonus it never applied. Nothing reads them today, which is
    // exactly why they were free to drift; anything that starts reading them should find the truth there.

    static {
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("divine_covenant")).displayName("Divine Covenant")
                .description("The light answers to those who fully commit.")
                .addRequiredItem(id("golden_gospel")).addRequiredItem(id("holy_emblem"))
                .addRequiredItem(id("celestial_core"))
                .addBonusEffect("Attack damage +15%").addBonusEffect("Max health +4")
                .addBonusEffect("Permanent Regeneration").hidden(false).build());

        // Isolation Oath
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("isolation_oath")).displayName("Isolation Oath")
                .description("Darkness rewards those who embrace solitude.")
                .addRequiredItem(id("the_isolation")).addRequiredItem(id("shadow_fragment"))
                .addRequiredItem(id("darkness_core"))
                .addBonusEffect("Attack damage +15%").addBonusEffect("Movement speed +20%")
                .hidden(false).build());

        // Twilight Accord
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("twilight_accord")).displayName("Twilight Accord")
                .description("Perfect balance. Neither force dominates.")
                .addRequiredItem(id("duality_codex")).addRequiredItem(id("eclipse_fragment"))
                .addRequiredItem(id("origin_fragment"))
                .addBonusEffect("Attack damage +10%").addBonusEffect("Armor +4")
                .hidden(false).build());

        // Warden Legacy
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("warden_legacy")).displayName("Warden Legacy")
                .description("The ancient guardian's power lives on.")
                .addRequiredItem(id("warden_heart")).addRequiredItem(id("darkness_core"))
                .addBonusEffect("Armor +8").addBonusEffect("Armor toughness +4")
                .addBonusEffect("Knockback resistance +50%").hidden(false).build());

        // Dragon Ascension
        ResonanceRegistry.register(ResonanceProfile.builder()
                .resonanceId(id("dragon_ascension")).displayName("Dragon Ascension")
                .description("The last dragon's essence empowers you.")
                .addRequiredItem(id("dragon_essence")).addRequiredItem(id("ancient_memory"))
                .addBonusEffect("Attack damage +8%").addBonusEffect("Max health +2")
                .hidden(false).build());
    }

    private static ResourceLocation id(String path) {
        return new ResourceLocation(Duality.MOD_ID, path);
    }
}
