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
    /** Per-player subset of the worn set whose effects are currently allowed to apply. */
    private static final Map<UUID, Set<ResourceLocation>> activeCache = new ConcurrentHashMap<>();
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
    public static void onPlayerLoggedIn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshImmediate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshImmediate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            refreshImmediate(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent event) {
        UUID pid = event.getEntity().getUUID();
        lastCombatTick.remove(pid);
        dominanceCache.remove(pid);
        activeCache.remove(pid);
        alignments.remove(pid);
    }

    private static void markCombat(ServerPlayer player) {
        lastCombatTick.put(player.getUUID(), (long) player.tickCount);
    }

    // ===== ALIGNMENT POLLING =====

    /**
     * Called by CuriosPoller. Counts items for dominance and refreshes the path scores, both
     * unconditionally; only the {@code AlignmentChanged} announcement below is gated on combat.
     * (This line used to read "updates scores (combat only)", which described the behaviour before
     * the duplicate {@code setScores} call inside the combat branch was removed.)
     *
     * <p>Runs in two passes, because a worn item is not necessarily an active one. The first pass
     * reads every worn item to decide which side the wearer is currently committed to; the second
     * discards the items that oppose that commitment and recounts from what is left. A suppressed
     * item therefore contributes nothing at all — no weight, no item count, no score, no effect on
     * the HUD figures — while staying exactly where its owner put it.
     */
    public static void onCuriosPoll(ServerPlayer player, Set<ResourceLocation> equipped) {
        UUID pid = player.getUUID();

        // Clean up expired combat state
        Long lastTick = lastCombatTick.get(pid);
        boolean inCombat = lastTick != null && (player.tickCount - lastTick) < COMBAT_TIMEOUT_TICKS;
        if (!inCombat) lastCombatTick.remove(pid);

        // Pass 1: provisional dominance, from everything worn.
        Dominance provisional = dominanceFrom(equipped);

        // Pass 2: drop what that dominance suppresses, then recount.
        //
        // Two passes are enough, and a third could not differ. Suppression only ever removes items
        // that oppose the provisional dominance, and removing an opposing item can only reinforce
        // it: under a provisional LIGHT the Dark and Balanced items leave, which drives darkItems
        // and balanceItems to zero while leaving lightItems untouched and non-zero, so the recount
        // yields LIGHT again. DARK is the mirror of that, and BALANCED suppresses nothing at all, so
        // its recount is the same count. The fixed point is reached here, not approached.
        Set<ResourceLocation> active = suppress(equipped, provisional);
        activeCache.put(pid, active);

        Tally counted = tally(active);
        Dominance dom = dominanceOf(counted);
        dominanceCache.put(pid, dom);

        int scoreEffDiff = Math.abs(counted.light() - counted.dark()) - counted.balance();
        if (scoreEffDiff < 0) scoreEffDiff = 0;

        PlayerAlignmentData data = alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
        data.setItemCounts(counted.lightItems(), counted.darkItems(), counted.balanceItems());

        // Path changes are only announced during combat, but the scores themselves always refresh —
        // equip gating reads them outside combat too. The previous code set the scores, then set them
        // again with identical arguments inside this branch and compared the path before and after,
        // so the comparison could never differ and the event was unreachable.
        AlignmentType old = data.getCurrentPath();
        data.setScores(counted.light(), counted.dark(), counted.balance(), scoreEffDiff);
        if (inCombat && data.getCurrentPath() != old) {
            MinecraftForge.EVENT_BUS.post(new AlignmentEvents.AlignmentChanged(
                    pid, old, data.getCurrentPath(), counted.light(), counted.dark(), counted.balance()));
        }

        com.ember.duality.network.ModNetwork.syncAlignment(player, data, dom);
    }

    /** Summed alignment weights and per-affinity item counts for one set of equipped ids. */
    private record Tally(int light, int dark, int balance,
                         int lightItems, int darkItems, int balanceItems) {}

    /**
     * Counts a set of equipped items by affinity and sums their weights in one pass. These used to be
     * two loops over the same set reading the same table twice.
     */
    @Nonnull
    private static Tally tally(@Nonnull Set<ResourceLocation> ids) {
        int lightItems = 0, darkItems = 0, balanceItems = 0;
        int light = 0, dark = 0, balance = 0;
        for (ResourceLocation id : ids) {
            AlignmentWeight weight = weightOf(id);
            if (weight.isNone()) continue;

            light += weight.light();
            dark += weight.dark();
            balance += weight.balance();

            if (weight.countsToward(Dominance.BALANCED)) balanceItems++;
            else if (weight.countsToward(Dominance.LIGHT)) lightItems++;
            else if (weight.countsToward(Dominance.DARK)) darkItems++;
        }
        return new Tally(light, dark, balance, lightItems, darkItems, balanceItems);
    }

    /** A single Light or Dark item gives dominance towards that path, provided it is not countered. */
    @Nonnull
    private static Dominance dominanceOf(@Nonnull Tally counted) {
        if (counted.lightItems() == 0 && counted.darkItems() == 0) return Dominance.BALANCED;
        if (counted.lightItems() > counted.darkItems()
                && (counted.lightItems() - counted.balanceItems()) > 0) return Dominance.LIGHT;
        if (counted.darkItems() > counted.lightItems()
                && (counted.darkItems() - counted.balanceItems()) > 0) return Dominance.DARK;
        return Dominance.BALANCED;
    }

    /**
     * The dominance a worn set produces, counting every item in it.
     *
     * <p>Public because the activation rule is stated in terms of it and is worth testing directly:
     * the guarantee this class makes is that {@code dominanceFrom(resolveActive(worn))} equals
     * {@code dominanceFrom(worn)}, which is what makes one filtering pass sufficient.
     */
    @Nonnull
    public static Dominance dominanceFrom(@Nonnull Set<ResourceLocation> equipped) {
        return dominanceOf(tally(equipped));
    }

    /**
     * The subset of a worn set whose effects apply, under the dominance that same worn set produces.
     *
     * <p>The pure form of what {@link #onCuriosPoll} does, split out so the fixed-point property can
     * be checked without a live player: applying this to its own result must return that result
     * unchanged.
     */
    @Nonnull
    public static Set<ResourceLocation> resolveActive(@Nonnull Set<ResourceLocation> equipped) {
        return suppress(equipped, dominanceFrom(equipped));
    }

    /** Everything in {@code equipped} that the given dominance does not suppress. */
    @Nonnull
    private static Set<ResourceLocation> suppress(@Nonnull Set<ResourceLocation> equipped,
                                                  @Nonnull Dominance dominance) {
        Set<ResourceLocation> active = new HashSet<>();
        for (ResourceLocation id : equipped) {
            if (!affinityOf(id).isSuppressedBy(dominance)) active.add(id);
        }
        return active;
    }

    // ===== QUERIES =====

    public static PlayerAlignmentData get(UUID pid) {
        return alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
    }

    public static Dominance getDominance(UUID pid) {
        return dominanceCache.getOrDefault(pid, Dominance.BALANCED);
    }

    public static void setClientDominance(UUID pid, Dominance dom) {
        dominanceCache.put(pid, dom != null ? dom : Dominance.BALANCED);
    }

    /**
     * The worn items whose effects are currently allowed to apply, as of the last poll.
     *
     * <p>An item missing from this set is still equipped — its stack has not moved and will not be
     * moved — it simply does nothing. Callers hand this to the effect engine and the resonance
     * manager in place of the raw worn set; both already remove everything an id owns when it leaves
     * their input and restore it when it comes back.
     *
     * @param fallback returned when no poll has completed for this player yet, so a player whose
     *                 alignment pass has not run keeps every effect rather than losing all of them
     */
    @Nonnull
    public static Set<ResourceLocation> activeEquipment(@Nonnull UUID pid,
                                                        @Nonnull Set<ResourceLocation> fallback) {
        Set<ResourceLocation> active = activeCache.get(pid);
        return active == null ? fallback : active;
    }

    /** The active worn set, or empty when no poll has completed for this player. */
    @Nonnull
    public static Set<ResourceLocation> activeEquipment(@Nonnull UUID pid) {
        return activeCache.getOrDefault(pid, Collections.emptySet());
    }

    /**
     * Whether one worn item's effects currently apply. Unknown players read as active, matching the
     * fail-open behaviour of {@link #activeEquipment(UUID, Set)}.
     */
    public static boolean isActive(@Nonnull UUID pid, @Nonnull ResourceLocation id) {
        Set<ResourceLocation> active = activeCache.get(pid);
        return active == null || active.contains(id);
    }

    public static int getEffectiveDiff(UUID pid) {
        PlayerAlignmentData data = get(pid);
        return data.getEffectiveDiff();
    }

    /**
     * Authoritative equipment gating check.
     * Evaluates item alignment affinity against player dominance and rarity requirements:
     * - COMMON / UNCOMMON: 0 requirement
     * - RARE: 8 score
     * - EPIC: 16 score
     * - LEGENDARY: 24 score
     * - MYTHIC: 32 score
     *
     * @return null if permitted, or the rejection reason string.
     */
    @javax.annotation.Nullable
    public static String validateEquipment(UUID pid, @javax.annotation.Nullable EquipmentProfile profile) {
        if (profile == null) return null;
        Affinity affinity = profile.affinity();
        if (affinity == Affinity.NEUTRAL) return null;

        Dominance dom = getDominance(pid);
        if (affinity.isBlockedBy(dom)) {
            if (affinity == Affinity.DARK) {
                return "Your soul rejects the darkness.";
            } else if (affinity == Affinity.LIGHT) {
                return "Your corruption cannot accept the light.";
            }
        }

        int requiredScore = switch (profile.rarity()) {
            case COMMON, UNCOMMON -> 0;
            case RARE -> 8;
            case EPIC -> 16;
            case LEGENDARY -> 24;
            case MYTHIC -> 32;
        };

        if (requiredScore > 0) {
            PlayerAlignmentData data = get(pid);
            if (affinity == Affinity.LIGHT) {
                if (data.getLightScore() < requiredScore) {
                    return "Requires at least " + requiredScore + " Light Alignment (" + profile.rarity().label() + ").";
                }
            } else if (affinity == Affinity.DARK) {
                if (data.getDarkScore() < requiredScore) {
                    return "Requires at least " + requiredScore + " Dark Alignment (" + profile.rarity().label() + ").";
                }
            } else if (affinity == Affinity.BALANCED) {
                if (data.getEffectiveDiff() > 15 && data.getBalanceScore() < (requiredScore / 2)) {
                    return "Requires balanced alignment (" + profile.rarity().label() + ").";
                }
            }
        }

        return null;
    }

    public static boolean isEquippable(UUID pid, @javax.annotation.Nullable EquipmentProfile profile) {
        return validateEquipment(pid, profile) == null;
    }

    /**
     * Force immediate recalculation — called by AlignmentValidator on equip/unequip.
     *
     * <p>Drives the whole poll rather than this class alone. It used to call {@link #onCuriosPoll}
     * by itself, which recomputed dominance at once but left the effect engine and the resonance
     * manager to catch up on their own schedule — so an item that had just become inactive kept its
     * attribute modifiers for up to a full poll interval. There is no recursion: the poller calls
     * {@code onCuriosPoll} directly, never back into this method.
     */
    public static void refreshImmediate(ServerPlayer player) {
        CuriosPoller.refresh(player);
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
