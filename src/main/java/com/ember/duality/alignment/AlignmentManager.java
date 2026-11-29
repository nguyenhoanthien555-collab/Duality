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
    /**
     * Per-player four-valued stance, computed from the worn set.
     *
     * <p>Kept beside {@link #dominanceCache} rather than replacing it because {@code Dominance} is on the
     * wire and is switched over exhaustively by {@code DualityStateResolver}. This is the authoritative
     * value; the dominance entry is derived from it via {@link AlignmentStance#toDominance()}.
     */
    private static final Map<UUID, AlignmentStance> stanceCache = new ConcurrentHashMap<>();
    /** Per-player subset of the worn set whose effects are currently allowed to apply. */
    private static final Map<UUID, Set<ResourceLocation>> activeCache = new ConcurrentHashMap<>();
    private static final long COMBAT_TIMEOUT_TICKS = 100; // 5 seconds

    public enum Dominance { LIGHT, DARK, BALANCED }

    // ===== THE RARITY LADDER =====

    /**
     * The ledger total a rarity demands before an item of that rarity may be worn.
     *
     * <p>One ladder, read against whichever ledger the item's own affinity pays into — Light items against
     * Light, Dark against Dark, Balance against Balance. Stated once here rather than inline at the gate so
     * the tooltip can quote the same figures the gate enforces.
     *
     * <p>Balance reads the same numbers as the poles. It used to be gated on a different rule entirely
     * ({@code effectiveDiff > 15 && balanceScore < required / 2}), which meant a fresh player wearing nothing
     * could equip a MYTHIC Balance relic outright: with no items, effectiveDiff is 0, the condition is false,
     * and the requirement never applied. The lenient rule was authored deliberately — the Balance artifact
     * line was designed so Concord Seal could be reached directly — but leniency and absence are different
     * things, and what was there was absence. The ladder keeps the intent by pricing Balance in Balance
     * weight, which the Balance line supplies generously: {@code balanced(6, 12)} pays 12, so two Balance
     * relics clear LEGENDARY and three clear MYTHIC.
     */
    public static int requiredScore(@Nonnull com.ember.duality.equipment.EquipmentRarity rarity) {
        return switch (rarity) {
            case COMMON, UNCOMMON -> 0;
            case RARE -> 8;
            case EPIC -> 16;
            case LEGENDARY -> 24;
            case MYTHIC -> 32;
        };
    }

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
        stanceCache.remove(pid);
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

        // Pass 1: the stance, from everything worn.
        //
        // From the worn set, not the active one, and that is load-bearing. CONTESTED exists precisely
        // because both poles are worn; filtering first would remove the very items that produce it and the
        // stance would read BALANCE, handing a Light+Dark loadout the balanced build's permissions — the
        // bug the fourth constant exists to name.
        AlignmentStance stance = stanceFrom(equipped);

        // Pass 2: drop what that stance suppresses, then total what is left.
        //
        // Two passes are enough and a third cannot differ, because filtering never changes the stance it
        // filtered under. Under LIGHT the Dark items leave, which lowers the Dark ledger and leaves Light
        // untouched, so light > dark still holds. DARK mirrors that. BALANCE suppresses nothing. CONTESTED
        // removes both poles, driving both ledgers to zero — which is BALANCE, not CONTESTED, and is the one
        // case where the stance of the active set differs from the stance of the worn set. That is why the
        // stance is cached from the worn set above and never recomputed from `active` below.
        Set<ResourceLocation> active = suppress(equipped, stance);
        activeCache.put(pid, active);

        Tally counted = tally(active);
        stanceCache.put(pid, stance);
        Dominance dom = stance.toDominance();
        dominanceCache.put(pid, dom);

        // Strain: how far from balanced the wearer reads, with Balance weight offsetting the gap. Unchanged
        // formula, and still only a display and threshold figure — no gate reads it now that the Balance
        // branch of validateEquipment prices Balance in Balance weight.
        int scoreEffDiff = Math.abs(counted.light() - counted.dark()) - counted.balance();
        if (scoreEffDiff < 0) scoreEffDiff = 0;

        PlayerAlignmentData data = alignments.computeIfAbsent(pid, k -> new PlayerAlignmentData());
        data.setItemCounts(counted.lightItems(), counted.darkItems(), counted.balanceItems());

        // Path changes are only announced during combat, but the scores themselves always refresh —
        // equip gating reads them outside combat too. The previous code set the scores, then set them
        // again with identical arguments inside this branch and compared the path before and after,
        // so the comparison could never differ and the event was unreachable.
        AlignmentType old = data.getCurrentPath();
        data.setScores(counted.light(), counted.dark(), counted.balance(), scoreEffDiff, stance);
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
     * Totals a set of equipped items into the three ledgers and counts them by affinity, in one pass.
     *
     * <p>Reads {@link AlignmentWeight#ledger()} rather than the raw triple, so each item pays into exactly
     * one ledger. Summing the raw values credited every Balance item to Light and Dark at once — see
     * {@code ledger()} for what that cost.
     */
    @Nonnull
    private static Tally tally(@Nonnull Set<ResourceLocation> ids) {
        int lightItems = 0, darkItems = 0, balanceItems = 0;
        int light = 0, dark = 0, balance = 0;
        for (ResourceLocation id : ids) {
            AlignmentWeight weight = weightOf(id).ledger();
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

    /**
     * The stance a worn set produces, from its Light and Dark ledger totals.
     *
     * <p>Public because the activation rule is stated in terms of it and is worth testing directly.
     */
    @Nonnull
    public static AlignmentStance stanceFrom(@Nonnull Set<ResourceLocation> equipped) {
        Tally counted = tally(equipped);
        return AlignmentStance.of(counted.light(), counted.dark());
    }

    /**
     * The three-valued dominance a worn set produces.
     *
     * <p>Derived from {@link #stanceFrom} rather than computed separately, so the two can never disagree
     * about the same loadout. It used to count items and subtract the Balance count from the leading pole's,
     * which meant a Balance artifact could knock a committed wearer back to BALANCED and switch their
     * opposing items on.
     */
    @Nonnull
    public static Dominance dominanceFrom(@Nonnull Set<ResourceLocation> equipped) {
        return stanceFrom(equipped).toDominance();
    }

    /**
     * The subset of a worn set whose effects apply, under the stance that same worn set produces.
     *
     * <p>The pure form of what {@link #onCuriosPoll} does, split out so it can be checked without a live
     * player.
     *
     * <p>Note that this is <i>not</i> idempotent for a contested loadout, and must not be expected to be:
     * one Light and one Dark item resolve to an empty active set, whose own stance is BALANCE, under which
     * both items would be active again. That is why the poll caches the stance from the worn set and filters
     * once, rather than iterating to a fixed point — see {@link #onCuriosPoll}. For every non-contested
     * loadout a second pass is a no-op.
     */
    @Nonnull
    public static Set<ResourceLocation> resolveActive(@Nonnull Set<ResourceLocation> equipped) {
        return suppress(equipped, stanceFrom(equipped));
    }

    /** Everything in {@code equipped} that the given stance does not suppress. */
    @Nonnull
    private static Set<ResourceLocation> suppress(@Nonnull Set<ResourceLocation> equipped,
                                                  @Nonnull AlignmentStance stance) {
        Set<ResourceLocation> active = new HashSet<>();
        for (ResourceLocation id : equipped) {
            if (affinityOf(id).isActiveUnder(stance)) active.add(id);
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

    /**
     * The player's four-valued stance, defaulting to {@link AlignmentStance#BALANCE} before the first poll.
     *
     * <p>This is the authoritative value. {@link #getDominance} is the same answer with BALANCE and
     * CONTESTED collapsed, kept for the wire and for the callers that already switch over three constants.
     */
    @Nonnull
    public static AlignmentStance getStance(UUID pid) {
        return stanceCache.getOrDefault(pid, AlignmentStance.BALANCE);
    }

    /**
     * Records the stance the server computed, on the client.
     *
     * <p>Sets the dominance from it rather than taking both, so the client cannot end up holding a stance
     * and a dominance that disagree.
     */
    public static void setClientStance(UUID pid, AlignmentStance stance) {
        AlignmentStance resolved = stance != null ? stance : AlignmentStance.BALANCE;
        stanceCache.put(pid, resolved);
        dominanceCache.put(pid, resolved.toDominance());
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
     * Why an item may not be worn, or {@code null} when it may.
     *
     * <p>Two questions, in this order, and nothing else:
     * <ol>
     *   <li><b>Stance.</b> Would this item be active in the wearer's current stance? A Dark item under a
     *       Light stance would not, so it is refused. Balance and Neutral items pass under every stance.
     *       This is {@link Affinity#isActiveUnder}, the same predicate that decides whether a worn item
     *       does anything — so the answer a player gets when equipping is the answer they keep.</li>
     *   <li><b>Ledger.</b> Does the ledger this item pays into reach {@link #requiredScore} for its rarity?
     *       A Light item reads the Light ledger, Dark reads Dark, Balance reads Balance.</li>
     * </ol>
     *
     * <p>Both rejections are returned as a structured {@link EquipRejection} so the caller can render the
     * numbers rather than a bare refusal.
     */
    @javax.annotation.Nullable
    public static EquipRejection checkEquip(UUID pid, @javax.annotation.Nullable EquipmentProfile profile) {
        if (profile == null) return null;
        // A player the engine holds no state for cannot be gated — and trying anyway evicted gear on relog.
        //
        // Curios validates every saved stack while the player's NBT is still loading: readTag runs during
        // PlayerList#load, before PlayerLoggedInEvent fires and before the first poll can rebuild this
        // class's caches (which the previous logout wiped, and which a server restart never filled). For
        // such a player the stance reads BALANCE — which suppresses nothing, so that half of the gate
        // already fails open — but the ledgers read as all-zero, so every gated RARE-or-better item
        // answered "shortfall" and Curios moved it into the inventory: relics and artifacts flew out of
        // their slots on every relog. The ledgers are derived from the very worn set being validated, so
        // they cannot be known yet either; permit here, and the login refresh enforces both rules with
        // identical numbers a moment later. The caches are the poll's footprint — on the server, the poll
        // is their only writer (the setClient* mirrors are client-side) — so their joint absence means no
        // poll has run. Fail-open on the same condition as activeEquipment and isActive, which unknown
        // players already read as fully active.
        if (!stanceCache.containsKey(pid) && !dominanceCache.containsKey(pid)) return null;
        Affinity affinity = profile.affinity();
        if (affinity == Affinity.NEUTRAL) return null;

        AlignmentStance stance = getStance(pid);
        if (!affinity.isActiveUnder(stance)) {
            return EquipRejection.stance(affinity, stance);
        }

        int required = requiredScore(profile.rarity());
        if (required <= 0) return null;

        PlayerAlignmentData data = get(pid);
        int current = ledgerScore(data, affinity);
        if (current < required) {
            return EquipRejection.shortfall(affinity, profile.rarity(), required, current);
        }
        return null;
    }

    /** The ledger total an item of the given affinity is measured against. */
    public static int ledgerScore(@Nonnull PlayerAlignmentData data, @Nonnull Affinity affinity) {
        return switch (affinity) {
            case LIGHT -> data.getLightScore();
            case DARK -> data.getDarkScore();
            case BALANCED -> data.getBalanceScore();
            case NEUTRAL -> 0;
        };
    }

    /**
     * Authoritative equipment gating check, as a message.
     *
     * <p>Thin wrapper over {@link #checkEquip} for the callers that only want text. New callers should
     * prefer {@code checkEquip}, whose result carries the figures.
     *
     * @return null if permitted, or the rejection reason
     */
    @javax.annotation.Nullable
    public static String validateEquipment(UUID pid, @javax.annotation.Nullable EquipmentProfile profile) {
        EquipRejection rejection = checkEquip(pid, profile);
        return rejection == null ? null : rejection.message().getString();
    }

    public static boolean isEquippable(UUID pid, @javax.annotation.Nullable EquipmentProfile profile) {
        return checkEquip(pid, profile) == null;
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
     * Whether the wearer's stance currently forbids an item.
     *
     * <p>The rule lives here because it is enforced in three places — both {@code canEquip}
     * overrides and the Curios change validator — and three copies of a gameplay rule is three
     * chances for them to disagree.
     */
    public static boolean isBlockedByDominance(@Nonnull ResourceLocation itemId, @Nonnull UUID pid) {
        return affinityOf(itemId).isBlockedBy(getStance(pid));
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
