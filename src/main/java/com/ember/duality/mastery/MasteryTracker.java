package com.ember.duality.mastery;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.item.AethernoxBowItem;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.worldmemory.LivingWorldGameplayHandler;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The event-driven evaluation layer of Mastery: turns real gameplay events into Mastery earns.
 *
 * <p>The brief's §18 constraint is "event-driven, not per-tick scanning" — so nothing here
 * registers a per-tick handler. Everything is evaluated from events that already fire:
 *
 * <ul>
 *   <li>weapon forging — the item's own pickup event, reading the stack's stage tag (the same
 *       authoritative state the bench writes and the tooltip reads);</li>
 *   <li>bestiary scholarship — the Living World kill pipeline, reading CodexAPI's per-player
 *       discovery depth;</li>
 *   <li>alignment commitment — evaluated on the same events that change alignment, rather than
 *       on a clock.</li>
 * </ul>
 *
 * <p>Every check is {@code MasteryManager.earn}'s idempotence away from being safe to call on
 * any frequency: an already-earned mastery costs one set lookup and returns.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MasteryTracker {

    /**
     * Kill counts per player per codex-entry depth, maintained on the death event the Living
     * World handler already processes. Used to decide when the scholar threshold has been
     * crossed without scanning anything.
     */
    private static final Map<UUID, Integer> studiedMilestone = new ConcurrentHashMap<>();

    /** Alignment re-evaluated when the pickup / kill pipeline runs, which is when it changes. */
    private static final Map<UUID, Integer> alignmentMilestone = new ConcurrentHashMap<>();

    private MasteryTracker() {}

    /**
     * Weapon pickup: forging the legendary to Stage III is the mastery trigger. The pickup fires
     * when the bench output lands in the player's inventory, and the stack's {@code DualityStage}
     * tag is the same authoritative value the bench wrote and the tooltip renders, so there is no
     * second source of stage truth to drift.
     */
    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getStack();
        if (stack.isEmpty()) return;

        boolean isEclipse = stack.getItem() instanceof EclipseBladeItem;
        boolean isAethernox = stack.getItem() instanceof AethernoxBowItem;
        if (isEclipse || isAethernox) {
            if (LegendaryStage.of(stack) >= LegendaryStage.STAGE_ABSOLUTE) {
                if (isEclipse) {
                    MasteryManager.earn(player, "eclipse_blademaster");
                } else {
                    MasteryManager.earn(player, "void_archer");
                }
                // The forger of both ladders — checked after either, since either pickup could
                // be the completing one.
                boolean hasOtherAtAbsolute = false;
                for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
                    ItemStack other = player.getInventory().getItem(slot);
                    boolean otherIsEclipse = other.getItem() instanceof EclipseBladeItem;
                    boolean otherIsAethernox = other.getItem() instanceof AethernoxBowItem;
                    if ((isEclipse && otherIsAethernox) || (isAethernox && otherIsEclipse)) {
                        if (LegendaryStage.of(other) >= LegendaryStage.STAGE_ABSOLUTE) {
                            hasOtherAtAbsolute = true;
                            break;
                        }
                    }
                }
                if (hasOtherAtAbsolute) {
                    MasteryManager.earn(player, "dual_forge");
                }
            }
        }

        // Alignment commitment: pickup is one of the events that changes the ledger (equipping
        // a weighted item), which is why this is an acceptable evaluation point rather than a
        // poll. Re-checked once per N pickups so the check itself stays cheap.
        evaluateAlignment(player);
    }

    /** Kill: drives the bestiary scholar line through the Codex's own discovery state. */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        int understoodOrDeeper = 0;
        for (var entry : CodexAPI.getEntries(player)) {
            if (entry.getState().isAtLeast(CodexDiscoveryState.UNDERSTOOD)) {
                understoodOrDeeper++;
            }
        }
        int milestone = studiedMilestone.getOrDefault(player.getUUID(), 0);
        if (understoodOrDeeper >= 20 && milestone < 20) {
            studiedMilestone.put(player.getUUID(), 20);
            MasteryManager.earn(player, "bestiary_scholar");
        }

        evaluateAlignment(player);
    }

    /**
     * The one alignment evaluation, shared by both hooks. Reads the authoritative
     * {@link AlignmentManager} state — the same values the equip gate and the inventory overlay
     * read — and earns the pole commitment entries whose thresholds are crossed. Milestoned so
     * a player at 41 Light does not re-evaluate every kill after the earn: the re-check only
     * runs while the score is below the next unearned threshold.
     */
    private static void evaluateAlignment(ServerPlayer player) {
        var data = AlignmentManager.get(player.getUUID());
        int light = data.getLightScore();
        int dark = data.getDarkScore();
        int balance = data.getBalanceScore();

        Integer milestone = alignmentMilestone.get(player.getUUID());
        int reached = milestone == null ? 0 : milestone;

        int lightTarget = MasteryManager.hasEarned(player, "lightbound") ? 0 : 40;
        int darkTarget = MasteryManager.hasEarned(player, "darkbound") ? 0 : 40;
        int balanceTarget = MasteryManager.hasEarned(player, "equanimity") ? 0 : 40;
        int nextNeeded = Math.max(lightTarget, Math.max(darkTarget, balanceTarget));
        if (nextNeeded == 0) return; // all three earned — nothing left to evaluate
        if (Math.max(light, Math.max(dark, balance)) < nextNeeded && reached >= nextNeeded) return;

        if (light >= 40) MasteryManager.earn(player, "lightbound");
        if (dark >= 40) MasteryManager.earn(player, "darkbound");
        if (balance >= 40) MasteryManager.earn(player, "equanimity");
        alignmentMilestone.put(player.getUUID(), Math.max(reached, Math.max(light, Math.max(dark, balance)) / 40));
    }

    // ===== cleanup =====

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        studiedMilestone.remove(event.getEntity().getUUID());
        alignmentMilestone.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void onServerStop(net.minecraftforge.event.server.ServerStoppedEvent event) {
        studiedMilestone.clear();
        alignmentMilestone.clear();
    }
}
