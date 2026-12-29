package com.ember.duality.element.skill.client;

import com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket;
import net.minecraft.resources.ResourceLocation;

import javax.annotation.Nullable;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client-side data store holding cast state, current/max Mana, equipped [G] / [H] Charm slot state,
 * live channel progress, and lightweight skill summaries for dedicated-server Charm tooltips.
 */
public final class ClientSkillData {

    /** Minimal skill metadata needed to render accurate Charm/Sigil/Ritual tooltips on a client. */
    public record SkillSummary(
            String displayName,
            double baseDamage,
            int castTimeTicks,
            boolean isInstant,
            int cooldownTicks,
            double manaCost
    ) {}

    private static int castStateOrdinal = 0;
    // Matches PlayerSkillState's own pool so the HUD's first frame -- drawn before the first state packet
    // arrives -- shows a full bar rather than a bar that is 62% full and then jumps.
    private static double currentMana = 160.0;
    private static double maxMana = 160.0;
    private static float channelProgress = 0.0f;
    private static int activeChannelSlot = -1;
    private static S2CPlayerSkillStatePacket.SlotSync slot0 = S2CPlayerSkillStatePacket.SlotSync.EMPTY;
    private static S2CPlayerSkillStatePacket.SlotSync slot1 = S2CPlayerSkillStatePacket.SlotSync.EMPTY;
    private static long lastSyncMs = 0L;

    /** Server-synced summary cache keyed by skill ID string, populated from equipped Charm slots. */
    private static final Map<String, SkillSummary> SYNCED_SUMMARIES = new ConcurrentHashMap<>();

    /**
     * Client-side fallback summaries for the 27 shipped Charm/Sigil/Ritual skills when a player on a
     * dedicated server hovers an item that has not yet been equipped and synced via
     * {@link S2CPlayerSkillStatePacket}. Values mirror {@code data/duality/duality/skills/*.json}.
     */
    private static final Map<String, SkillSummary> FALLBACK_SUMMARIES = Map.ofEntries(
            // 9 Charm skills
            Map.entry("duality:water_blade", new SkillSummary("Water Blade", 10.0, 0, true, 30, 15.0)),
            Map.entry("duality:fireball", new SkillSummary("Fireball", 8.0, 0, true, 40, 25.0)),
            Map.entry("duality:ice_spear", new SkillSummary("Ice Spear", 12.0, 0, true, 60, 30.0)),
            Map.entry("duality:lightning_strike", new SkillSummary("Lightning Strike", 18.0, 0, true, 80, 40.0)),
            Map.entry("duality:rock_spike", new SkillSummary("Rock Spike", 11.0, 0, true, 35, 20.0)),
            Map.entry("duality:thorn_whip", new SkillSummary("Thorn Whip", 9.0, 0, true, 30, 18.0)),
            Map.entry("duality:wind_blade", new SkillSummary("Wind Blade", 10.0, 0, true, 40, 25.0)),
            Map.entry("duality:radiant_beam", new SkillSummary("Radiant Beam", 14.0, 0, true, 45, 25.0)),
            Map.entry("duality:void_burst", new SkillSummary("Void Burst", 16.0, 0, true, 80, 40.0)),
            // 9 Sigil skills
            Map.entry("duality:infernal_sigil", new SkillSummary("Infernal Sigil", 17.0, 14, false, 50, 36.0)),
            Map.entry("duality:tidal_sigil", new SkillSummary("Tidal Sigil", 19.0, 12, false, 40, 26.0)),
            Map.entry("duality:verdant_sigil", new SkillSummary("Verdant Sigil", 15.0, 13, false, 40, 28.0)),
            Map.entry("duality:storm_sigil", new SkillSummary("Storm Sigil", 28.0, 16, false, 88, 54.0)),
            Map.entry("duality:frost_sigil", new SkillSummary("Frost Sigil", 20.0, 15, false, 70, 42.0)),
            Map.entry("duality:seismic_sigil", new SkillSummary("Seismic Sigil", 21.0, 14, false, 48, 32.0)),
            Map.entry("duality:tempest_sigil", new SkillSummary("Tempest Sigil", 17.0, 12, false, 48, 36.0)),
            Map.entry("duality:solar_sigil", new SkillSummary("Solar Sigil", 24.0, 15, false, 56, 40.0)),
            Map.entry("duality:abyssal_sigil", new SkillSummary("Abyssal Sigil", 25.0, 18, false, 90, 56.0)),
            // 9 Ritual skills
            Map.entry("duality:infernal_ritual", new SkillSummary("Infernal Ritual", 30.0, 70, false, 340, 80.0)),
            Map.entry("duality:tidal_ritual", new SkillSummary("Tidal Ritual", 28.0, 60, false, 280, 72.0)),
            Map.entry("duality:verdant_ritual", new SkillSummary("Verdant Ritual", 24.0, 65, false, 300, 70.0)),
            Map.entry("duality:storm_ritual", new SkillSummary("Storm Ritual", 38.0, 50, false, 360, 84.0)),
            Map.entry("duality:frost_ritual", new SkillSummary("Frost Ritual", 28.0, 70, false, 320, 74.0)),
            Map.entry("duality:seismic_ritual", new SkillSummary("Seismic Ritual", 30.0, 75, false, 300, 76.0)),
            Map.entry("duality:tempest_ritual", new SkillSummary("Tempest Ritual", 26.0, 55, false, 260, 68.0)),
            Map.entry("duality:solar_ritual", new SkillSummary("Solar Ritual", 34.0, 68, false, 320, 78.0)),
            Map.entry("duality:abyssal_ritual", new SkillSummary("Abyssal Ritual", 36.0, 72, false, 380, 82.0))
    );

    /**
     * Wall-clock time of the last mana change, used by the HUD to decide mana bar visibility.
     * Zero until the first change, so the bar starts hidden.
     */
    private static long lastManaChangeMs = 0L;

    private ClientSkillData() {}

    public static void updatePlayerState(S2CPlayerSkillStatePacket pkt) {
        castStateOrdinal = pkt.castStateOrdinal();
        if (pkt.currentMana() != currentMana || pkt.maxMana() != maxMana) {
            lastManaChangeMs = System.currentTimeMillis();
        }
        currentMana = pkt.currentMana();
        maxMana = pkt.maxMana();
        channelProgress = Math.max(0.0f, Math.min(1.0f, pkt.channelProgress()));
        activeChannelSlot = pkt.activeChannelSlot();
        slot0 = pkt.slot0() != null ? pkt.slot0() : S2CPlayerSkillStatePacket.SlotSync.EMPTY;
        slot1 = pkt.slot1() != null ? pkt.slot1() : S2CPlayerSkillStatePacket.SlotSync.EMPTY;
        lastSyncMs = System.currentTimeMillis();

        cacheSummary(slot0);
        cacheSummary(slot1);
    }

    private static void cacheSummary(S2CPlayerSkillStatePacket.SlotSync slot) {
        if (slot == null || !slot.isEquipped()) return;
        String name = slot.displayName() != null && !slot.displayName().isEmpty()
                ? slot.displayName()
                : slot.skillId();
        SYNCED_SUMMARIES.put(slot.skillId(), new SkillSummary(
                name,
                slot.baseDamage(),
                slot.castTimeTicks(),
                slot.isInstant(),
                slot.totalCooldownTicks(),
                slot.manaCost()
        ));
    }

    /** Clears transient client skill state on disconnect. */
    public static void reset() {
        castStateOrdinal = 0;
        currentMana = 160.0;
        maxMana = 160.0;
        channelProgress = 0.0f;
        activeChannelSlot = -1;
        slot0 = S2CPlayerSkillStatePacket.SlotSync.EMPTY;
        slot1 = S2CPlayerSkillStatePacket.SlotSync.EMPTY;
        lastSyncMs = 0L;
        lastManaChangeMs = 0L;
        SYNCED_SUMMARIES.clear();
    }

    /**
     * Resolves a lightweight skill summary on the client: live server-synced entry first, then the
     * shipped static baseline fallback.
     */
    @Nullable
    public static SkillSummary getSkillSummary(@Nullable ResourceLocation skillId) {
        if (skillId == null) return null;
        String key = skillId.toString();
        SkillSummary synced = SYNCED_SUMMARIES.get(key);
        return synced != null ? synced : FALLBACK_SUMMARIES.get(key);
    }

    public static S2CPlayerSkillStatePacket.SlotSync getSlot(int index) {
        return index == 0 ? slot0 : (index == 1 ? slot1 : S2CPlayerSkillStatePacket.SlotSync.EMPTY);
    }

    /** Smoothly interpolated remaining cooldown ticks for HUD rendering between periodic sync packets. */
    public static float getInterpolatedRemainingCooldownTicks(int index) {
        S2CPlayerSkillStatePacket.SlotSync slot = getSlot(index);
        if (!slot.isEquipped() || slot.remainingCooldownTicks() <= 0) return 0.0f;
        if (lastSyncMs <= 0L) return slot.remainingCooldownTicks();
        float elapsedTicks = (System.currentTimeMillis() - lastSyncMs) / 50.0f;
        return Math.max(0.0f, slot.remainingCooldownTicks() - Math.max(0.0f, elapsedTicks));
    }

    /** Wall-clock millisecond stamp of the last mana change; 0 when mana has never changed. */
    public static long getLastManaChangeMs() { return lastManaChangeMs; }

    public static int getCastStateOrdinal() { return castStateOrdinal; }
    public static double getCurrentMana() { return currentMana; }
    public static double getMaxMana() { return maxMana; }
    public static float getChannelProgress() { return channelProgress; }
    public static int getActiveChannelSlot() { return activeChannelSlot; }

    @Deprecated
    public static String getVisionId() { return ""; }
    @Deprecated
    public static double getUltimateEnergy() { return 0.0; }
}
