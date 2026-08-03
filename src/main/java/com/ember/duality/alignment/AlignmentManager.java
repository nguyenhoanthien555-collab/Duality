package com.ember.duality.alignment;

import com.ember.duality.CuriosPoller;
import com.ember.duality.Duality;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Combat-driven alignment system.
 * Alignment only changes during combat. Freezes 5 seconds after combat ends.
 * Dominance determines equipment restrictions.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AlignmentManager {

    private static final Map<UUID, PlayerAlignmentData> alignments = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastCombatTick = new ConcurrentHashMap<>();
    private static final Map<UUID, Dominance> dominanceCache = new ConcurrentHashMap<>();
    private static final long COMBAT_TIMEOUT_TICKS = 100; // 5 seconds

    /** {light, dark, balance} */
    private static final Map<String, int[]> ITEM_SCORES = new LinkedHashMap<>();
    static {
        // Artifacts
        ITEM_SCORES.put("duality:shadow_fragment", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:holy_emblem", new int[]{8, 0, 0});
        ITEM_SCORES.put("duality:warden_heart", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:elemental_core", new int[]{0, 0, 8});
        ITEM_SCORES.put("duality:ancient_memory", new int[]{0, 0, 5});
        ITEM_SCORES.put("duality:eclipse_fragment", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:abyssal_memory", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:abyssal_crown", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:saint_halo", new int[]{8, 0, 0});
        ITEM_SCORES.put("duality:warrior_oath", new int[]{4, 0, 8});
        // Books
        ITEM_SCORES.put("duality:golden_gospel", new int[]{8, 0, 0});
        ITEM_SCORES.put("duality:the_isolation", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:duality_codex", new int[]{4, 4, 8});
        // Relics
        ITEM_SCORES.put("duality:darkness_core", new int[]{0, 12, 0});
        ITEM_SCORES.put("duality:nether_soul", new int[]{0, 12, 0});
        ITEM_SCORES.put("duality:dragon_essence", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:void_crystal", new int[]{0, 6, 6});
        ITEM_SCORES.put("duality:duality_fragment", new int[]{6, 6, 8});
        ITEM_SCORES.put("duality:celestial_core", new int[]{12, 0, 0});
        ITEM_SCORES.put("duality:origin_fragment", new int[]{6, 6, 12});
        // Sprint Artifacts — Light
        ITEM_SCORES.put("duality:sunfire_emblem", new int[]{8, 0, 0});
        ITEM_SCORES.put("duality:holy_crest", new int[]{8, 0, 0});
        ITEM_SCORES.put("duality:celestial_charm", new int[]{8, 0, 0});
        // Sprint Artifacts — Dark
        ITEM_SCORES.put("duality:void_heart", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:shadow_band", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:dark_amulet", new int[]{0, 8, 0});
        ITEM_SCORES.put("duality:abyssal_talisman", new int[]{0, 8, 0});
        // Sprint Artifacts — Balanced
        ITEM_SCORES.put("duality:chrono_pendant", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:aether_ring", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:equinox_crown", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:titan_core", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:phantom_mirror", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:lightning_orb", new int[]{4, 4, 8});
        ITEM_SCORES.put("duality:frost_crystal", new int[]{4, 4, 8});
        // Sprint Relics
        ITEM_SCORES.put("duality:relic_of_sol", new int[]{12, 0, 0});
        ITEM_SCORES.put("duality:relic_of_luna", new int[]{6, 6, 8});
        ITEM_SCORES.put("duality:relic_of_aether", new int[]{12, 0, 0});
        ITEM_SCORES.put("duality:relic_of_abyss", new int[]{0, 12, 0});
        ITEM_SCORES.put("duality:relic_of_time", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_war", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_peace", new int[]{12, 0, 0});
        ITEM_SCORES.put("duality:relic_of_storms", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_frost", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_flames", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_blood", new int[]{0, 12, 0});
        ITEM_SCORES.put("duality:relic_of_lightning", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_shadows", new int[]{0, 12, 0});
        ITEM_SCORES.put("duality:relic_of_harmony", new int[]{6, 6, 12});
        ITEM_SCORES.put("duality:relic_of_void", new int[]{0, 12, 0});
    }

    public enum Dominance { LIGHT, DARK, BALANCED }

    private AlignmentManager() {}

    // ===== COMBAT TRACKING =====

    @SubscribeEvent
    public static void onPlayerAttack(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player)
            markCombat(player);
        if (event.getEntity() instanceof ServerPlayer player)
            markCombat(player);
    }

    @SubscribeEvent
    public static void onPlayerKill(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof ServerPlayer player)
            markCombat(player);
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        lastCombatTick.remove(pid);
        dominanceCache.remove(pid);
        alignments.remove(pid);
    }

    private static void markCombat(ServerPlayer player) {
        lastCombatTick.put(player.getUUID(), (long) player.tickCount);
    }

    public static boolean isInCombat(UUID pid) {
        // We need the player's tickCount. Use a fallback: if we've seen combat recently.
        Long tick = lastCombatTick.get(pid);
        return tick != null; // Will be cleaned up by onCuriosPoll
    }

    // ===== ALIGNMENT POLLING =====

    /** Called by CuriosPoller. Counts items for dominance (always), updates scores (combat only). */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();

        // Clean up expired combat state
        Long lastTick = lastCombatTick.get(pid);
        boolean inCombat = lastTick != null && (player.tickCount - lastTick) < COMBAT_TIMEOUT_TICKS;
        if (!inCombat) lastCombatTick.remove(pid);

        // Count equipped items by affinity for dominance
        int lightItems = 0, darkItems = 0, balanceItems = 0;
        for (ResourceLocation id : equipped) {
            int[] scores = ITEM_SCORES.get(id.toString());
            if (scores == null) continue;
            if (scores[2] >= scores[0] && scores[2] >= scores[1] && scores[2] > 0) balanceItems++;
            else if (scores[0] > scores[1]) lightItems++;
            else if (scores[1] > scores[0]) darkItems++;
        }

        // Dominance: effective_diff = (Light - Dark) - Balance
        // Balance items directly reduce the Light/Dark difference
        int effectiveDiff = (lightItems - darkItems) - balanceItems;
        Dominance dom;
        if (effectiveDiff >= 2) dom = Dominance.LIGHT;
        else if (effectiveDiff <= -2) dom = Dominance.DARK;
        else dom = Dominance.BALANCED;
        // Pure balance / no items = always BALANCED
        if (lightItems == 0 && darkItems == 0) dom = Dominance.BALANCED;
        dominanceCache.put(pid, dom);

        // Accumulate alignment scores (always, for HUD)
        int light = 0, dark = 0, balance = 0;
        for (ResourceLocation id : equipped) {
            int[] scores = ITEM_SCORES.get(id.toString());
            if (scores != null) { light += scores[0]; dark += scores[1]; balance += scores[2]; }
        }

        int scoreEffDiff = Math.abs(light - dark) - balance;
        if (scoreEffDiff < 0) scoreEffDiff = 0;

        PlayerAlignmentData data = alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
        data.setScores(light, dark, balance, scoreEffDiff);

        // Only fire path-change events during combat
        if (inCombat) {
            AlignmentType old = data.getCurrentPath();
            // Recalculate path with combat context
            data.setScores(light, dark, balance, scoreEffDiff);
            if (data.getCurrentPath() != old) {
                MinecraftForge.EVENT_BUS.post(new AlignmentEvents.AlignmentChanged(
                        pid, old, data.getCurrentPath(), light, dark, balance));
            }
        }
    }

    // ===== QUERIES =====

    public static PlayerAlignmentData get(UUID pid) {
        return alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
    }

    public static Dominance getDominance(UUID pid) {
        return dominanceCache.getOrDefault(pid, Dominance.BALANCED);
    }

    public static int getEffectiveDiff(UUID pid) {
        PlayerAlignmentData data = get(pid);
        return data.getEffectiveDiff();
    }

    /** Force immediate recalculation — called by AlignmentValidator on equip/unequip. */
    public static void refreshImmediate(ServerPlayer player) {
        UUID pid = player.getUUID();
        Set<ResourceLocation> equipped = CuriosPoller.scanAll(player);
        onCuriosPoll(player, equipped);
    }

    /** Check if a specific item ID is Light, Dark, or Balanced. */
    public static String getItemAffinity(String itemId) {
        int[] scores = ITEM_SCORES.get(itemId);
        if (scores == null) return "neutral";
        if (scores[2] >= scores[0] && scores[2] >= scores[1] && scores[2] > 0) return "balanced";
        if (scores[0] > scores[1]) return "light";
        if (scores[1] > scores[0]) return "dark";
        return "neutral";
    }

    /** Returns {lightCount, darkCount, balanceCount} for the player. */
    public static int[] getItemCounts(UUID pid) {
        PlayerAlignmentData data = get(pid);
        return new int[]{data.getLightScore() / 8, data.getDarkScore() / 8, data.getBalanceScore() / 8};
    }
}
