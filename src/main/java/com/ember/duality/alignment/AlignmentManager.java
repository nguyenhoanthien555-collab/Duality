package com.ember.duality.alignment;

import com.ember.duality.CuriosPoller;
import com.ember.duality.Duality;
import com.ember.duality.equipment.EquipmentProfile;
import com.ember.duality.equipment.EquipmentProfileLookup;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nonnull;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Combat-driven alignment system.
 * Alignment only changes during combat. Freezes 5 seconds after combat ends.
 * Dominance determines equipment restrictions.
 *
 * <p>The per-item weights this engine sums are declared on the equipment profiles, not here. A
 * hardcoded id-to-scores table used to live in this class, which meant every new artifact had to be
 * added to the engine as well as to the registry — and any that was not silently contributed
 * nothing.
 */
@Mod.EventBusSubscriber(modid = Duality.MOD_ID)
public final class AlignmentManager {

    private static final Map<UUID, PlayerAlignmentData> alignments = new ConcurrentHashMap<>();
    private static final Map<UUID, Long> lastCombatTick = new ConcurrentHashMap<>();
    private static final Map<UUID, Dominance> dominanceCache = new ConcurrentHashMap<>();
    private static final long COMBAT_TIMEOUT_TICKS = 100; // 5 seconds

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

    // ===== ALIGNMENT POLLING =====

    /** Called by CuriosPoller. Counts items for dominance (always), updates scores (combat only). */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();

        // Clean up expired combat state
        Long lastTick = lastCombatTick.get(pid);
        boolean inCombat = lastTick != null && (player.tickCount - lastTick) < COMBAT_TIMEOUT_TICKS;
        if (!inCombat) lastCombatTick.remove(pid);

        // Count equipped items by affinity for dominance, and sum their weights for the HUD, in one
        // pass. These used to be two loops over the same set reading the same table twice.
        int lightItems = 0, darkItems = 0, balanceItems = 0;
        int light = 0, dark = 0, balance = 0;
        for (ResourceLocation id : equipped) {
            AlignmentWeight weight = weightOf(id);
            if (weight.isNone()) continue;

            light += weight.light();
            dark += weight.dark();
            balance += weight.balance();

            if (weight.countsToward(Dominance.BALANCED)) balanceItems++;
            else if (weight.countsToward(Dominance.LIGHT)) lightItems++;
            else if (weight.countsToward(Dominance.DARK)) darkItems++;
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

        int scoreEffDiff = Math.abs(light - dark) - balance;
        if (scoreEffDiff < 0) scoreEffDiff = 0;

        PlayerAlignmentData data = alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
        data.setItemCounts(lightItems, darkItems, balanceItems);

        // Path changes are only announced during combat, but the scores themselves always refresh —
        // equip gating reads them outside combat too. The previous code set the scores, then set them
        // again with identical arguments inside this branch and compared the path before and after,
        // so the comparison could never differ and the event was unreachable.
        AlignmentType old = data.getCurrentPath();
        data.setScores(light, dark, balance, scoreEffDiff);
        if (inCombat && data.getCurrentPath() != old) {
            MinecraftForge.EVENT_BUS.post(new AlignmentEvents.AlignmentChanged(
                    pid, old, data.getCurrentPath(), light, dark, balance));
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

    /**
     * The alignment weight an equipped item contributes, or {@link AlignmentWeight#NONE} when the
     * item is not equipment this engine manages.
     */
    @Nonnull
    private static AlignmentWeight weightOf(@Nonnull ResourceLocation id) {
        EquipmentProfile profile = EquipmentProfileLookup.find(id);
        return profile == null ? AlignmentWeight.NONE : profile.alignmentWeight();
    }

    /**
     * The affinity of a specific item, from its profile.
     *
     * <p>Unmanaged and unparseable ids read as {@link Affinity#NEUTRAL}, which callers treat as
     * "no restriction" — the same answer the old score table gave for a missing key.
     */
    @Nonnull
    public static Affinity affinityOf(String itemId) {
        ResourceLocation id = itemId == null ? null : ResourceLocation.tryParse(itemId);
        return id == null ? Affinity.NEUTRAL : affinityOf(id);
    }

    /** The affinity of a specific item, derived from its alignment weight. */
    @Nonnull
    public static Affinity affinityOf(@Nonnull ResourceLocation id) {
        // Derived from the weight, not from the profile's declared token: the retired score table
        // was the sole authority for equip gating, and it only ever knew weights. Where a profile's
        // declared token disagrees with its weight, the startup audit reports it rather than letting
        // this method silently change which items a player can wear.
        return weightOf(id).affinity();
    }

    /** Check if a specific item ID is Light, Dark, or Balanced. */
    @Nonnull
    public static String getItemAffinity(String itemId) {
        return affinityOf(itemId).token();
    }

    /**
     * Whether dominance currently forbids a player from wearing an item.
     *
     * <p>The rule lives here because it is enforced in three places — both {@code canEquip}
     * overrides and the Curios change validator — and three copies of a gameplay rule is three
     * chances for them to disagree.
     */
    public static boolean isBlockedByDominance(@Nonnull ResourceLocation itemId, @Nonnull UUID pid) {
        return affinityOf(itemId).isBlockedBy(getDominance(pid));
    }

    /**
     * Returns {lightCount, darkCount, balanceCount} for the player.
     *
     * <p>Reads the counts the poll actually made. They used to be reconstructed by dividing each
     * score by a hardcoded 8, which only held if every item weighed exactly 8 — real weights range
     * across 4, 5, 6, 8 and 12, so the reconstruction was wrong for most loadouts and the error fed
     * straight into corruption cleansing, ally healing and Sacred Ground scaling.
     */
    public static int[] getItemCounts(UUID pid) {
        PlayerAlignmentData data = get(pid);
        return new int[]{data.getLightItems(), data.getDarkItems(), data.getBalanceItems()};
    }
}
