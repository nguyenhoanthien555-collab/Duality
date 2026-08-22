package com.ember.duality.element.skill.client;

import com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket;

/**
 * Client-side data store holding active vision ID, cast state, current Mana, max Mana, and ultimate energy for HUD rendering.
 */
public final class ClientSkillData {

    private static String visionId = "duality:fire_vision";
    private static int castStateOrdinal = 0;
    // Matches PlayerSkillState's own pool so the HUD's first frame -- drawn before the first state packet
    // arrives -- shows a full bar rather than a bar that is 62% full and then jumps.
    private static double currentMana = 160.0;
    private static double maxMana = 160.0;
    private static double ultimateEnergy = 0.0;

    /**
     * Wall-clock time of the last mana change, used by the HUD to decide mana bar visibility.
     * Zero until the first change, so the bar starts hidden.
     */
    private static long lastManaChangeMs = 0L;

    private ClientSkillData() {}

    public static void updatePlayerState(S2CPlayerSkillStatePacket pkt) {
        visionId = pkt.visionId();
        castStateOrdinal = pkt.castStateOrdinal();
        if (pkt.currentMana() != currentMana || pkt.maxMana() != maxMana) {
            lastManaChangeMs = System.currentTimeMillis();
        }
        currentMana = pkt.currentMana();
        maxMana = pkt.maxMana();
        ultimateEnergy = pkt.ultimateEnergy();
    }

    /** Wall-clock millisecond stamp of the last mana change; 0 when mana has never changed. */
    public static long getLastManaChangeMs() { return lastManaChangeMs; }

    public static String getVisionId() { return visionId; }
    public static int getCastStateOrdinal() { return castStateOrdinal; }
    public static double getCurrentMana() { return currentMana; }
    public static double getMaxMana() { return maxMana; }
    public static double getUltimateEnergy() { return ultimateEnergy; }
}
