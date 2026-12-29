package com.ember.duality.mastery;

import com.ember.duality.Duality;
import com.ember.duality.alignment.AlignmentManager;
import com.ember.duality.codex.CodexAPI;
import com.ember.duality.codex.CodexCategory;
import com.ember.duality.codex.CodexDiscoveryState;
import com.ember.duality.codex.CodexRegistry;
import com.ember.duality.item.AethernoxBowItem;
import com.ember.duality.item.EclipseBladeItem;
import com.ember.duality.item.ElementCharmItem;
import com.ember.duality.item.ElementSigilItem;
import com.ember.duality.item.LegendaryStage;
import com.ember.duality.worldmemory.WorldMemoryData;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The event-driven evaluation layer of Mastery: turns real gameplay events into Mastery earns.
 * Zero per-tick scanning — evaluates strictly on pickup, craft, kill, login, and reaction discovery.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class MasteryTracker {

    private static final Map<UUID, Integer> studiedMilestone = new ConcurrentHashMap<>();
    private static final Map<UUID, Integer> alignmentMilestone = new ConcurrentHashMap<>();

    private MasteryTracker() {}

    @SubscribeEvent
    public static void onItemPickup(PlayerEvent.ItemPickupEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getStack();
        if (stack.isEmpty()) return;

        evaluateLegendaryItem(player, stack);
        evaluateFocusItem(player, stack);
        evaluateAlignment(player);
    }

    @SubscribeEvent
    public static void onItemCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        ItemStack stack = event.getCrafting();
        if (stack.isEmpty()) return;

        evaluateLegendaryItem(player, stack);
        evaluateFocusItem(player, stack);
        evaluateAlignment(player);
        evaluateWorldHistorian(player);
    }

    @SubscribeEvent
    public static void onPlayerLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        evaluateWorldHistorian(player);
        evaluateReactionAlchemist(player);
    }

    private static void evaluateLegendaryItem(ServerPlayer player, ItemStack stack) {
        boolean isEclipse = stack.getItem() instanceof EclipseBladeItem;
        boolean isAethernox = stack.getItem() instanceof AethernoxBowItem;
        if (!isEclipse && !isAethernox) return;
        if (LegendaryStage.of(stack) < LegendaryStage.STAGE_ABSOLUTE) return;

        if (isEclipse) {
            MasteryManager.earn(player, "eclipse_blademaster");
        } else {
            MasteryManager.earn(player, "void_archer");
        }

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

    private static void evaluateFocusItem(ServerPlayer player, ItemStack stack) {
        boolean isSigilOrRitual = stack.getItem() instanceof ElementSigilItem
                || (stack.getItem() instanceof ElementCharmItem charm
                && charm.getSkillId().getPath().endsWith("_ritual"));
        if (isSigilOrRitual) {
            MasteryManager.earn(player, "focus_artificer");
        }
    }

    /** Kill: drives the bestiary scholar line using CodexCategory.BESTIARY entries only. */
    @SubscribeEvent
    public static void onLivingDeath(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;

        int understoodOrDeeper = 0;
        for (var entry : CodexAPI.getEntries(player)) {
            if (!entry.getState().isAtLeast(CodexDiscoveryState.UNDERSTOOD)) continue;
            var def = CodexRegistry.get(entry.getEntryId());
            boolean isBestiary = CodexCategory.BESTIARY.equals(entry.getCategory())
                    || (def != null && CodexCategory.BESTIARY.equals(def.getCategory()));
            if (isBestiary) {
                understoodOrDeeper++;
            }
        }
        int milestone = studiedMilestone.getOrDefault(player.getUUID(), 0);
        if (understoodOrDeeper >= 20 && milestone < 20) {
            studiedMilestone.put(player.getUUID(), 20);
            MasteryManager.earn(player, "bestiary_scholar");
        }

        evaluateAlignment(player);
        evaluateWorldHistorian(player);
    }

    /** Earns World Historian once the world's Chronicle holds 30 or more entries. */
    public static void evaluateWorldHistorian(@Nonnull ServerPlayer player) {
        if (MasteryManager.hasEarned(player, "world_historian")) return;
        int records = WorldMemoryData.get(player.serverLevel()).getChronicleRecords().size();
        if (records >= 30) {
            MasteryManager.earn(player, "world_historian");
        }
    }

    /** Earns Reaction Alchemist once the player has discovered 12 Reaction entries in the Codex. */
    public static void evaluateReactionAlchemist(@Nonnull ServerPlayer player) {
        if (MasteryManager.hasEarned(player, "reaction_alchemist")) return;
        int discovered = 0;
        for (var entry : CodexAPI.getEntries(player)) {
            if (!entry.getState().isDiscovered()) continue;
            var def = CodexRegistry.get(entry.getEntryId());
            boolean isReaction = CodexCategory.REACTIONS.equals(entry.getCategory())
                    || (def != null && CodexCategory.REACTIONS.equals(def.getCategory()));
            if (isReaction) {
                discovered++;
            }
        }
        if (discovered >= 12) {
            MasteryManager.earn(player, "reaction_alchemist");
        }
    }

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
        if (nextNeeded == 0) return;
        if (Math.max(light, Math.max(dark, balance)) < nextNeeded && reached >= nextNeeded) return;

        if (light >= 40) MasteryManager.earn(player, "lightbound");
        if (dark >= 40) MasteryManager.earn(player, "darkbound");
        if (balance >= 40) MasteryManager.earn(player, "equanimity");
        alignmentMilestone.put(player.getUUID(), Math.max(reached, Math.max(light, Math.max(dark, balance)) / 40));
    }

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
