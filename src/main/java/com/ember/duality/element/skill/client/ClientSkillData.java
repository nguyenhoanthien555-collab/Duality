package com.ember.duality.element.skill.client;

import com.ember.duality.element.skill.controller.S2CPlayerSkillStatePacket;

/**
 * Client-side data store holding active vision ID, cast state, current Mana, max Mana, and ultimate energy for HUD rendering.
 */
public final class ClientSkillData {

    private static String visionId = "duality:fire_vision";
    private static int castStateOrdinal = 0;
    private static double currentMana = 100.0;
    private static double maxMana = 100.0;
    private static double ultimateEnergy = 0.0;

    private ClientSkillData() {}

    public static void updatePlayerState(S2CPlayerSkillStatePacket pkt) {
        visionId = pkt.visionId();
        castStateOrdinal = pkt.castStateOrdinal();
        currentMana = pkt.currentMana();
        maxMana = pkt.maxMana();
        ultimateEnergy = pkt.ultimateEnergy();
    }

    public static String getVisionId() { return visionId; }
    public static int getCastStateOrdinal() { return castStateOrdinal; }
    public static double getCurrentMana() { return currentMana; }
    public static double getMaxMana() { return maxMana; }
    public static double getUltimateEnergy() { return ultimateEnergy; }
}
