package com.ember.duality.eclipse;

/**
 * Pure client-side mirror of the local player's v3.1.0 Eclipse Blade state, updated exclusively
 * by {@link EclipseMartialSyncPacket} and cleared on client logout.
 */
public final class EclipseMartialClientState {

    private static volatile int qi;
    private static volatile int comboStep;
    private static volatile int activeChargeTier;
    private static volatile int chargeProgress;
    private static volatile int cooldownRemainingTicks;
    private static volatile int cooldownTotalTicks;
    private static volatile boolean dragonSlayerActive;

    private EclipseMartialClientState() {}

    public static void update(int newQi, int newComboStep,
                              int newChargeTier, int newChargeProgress,
                              int newCdRemaining, int newCdTotal,
                              boolean newDragonSlayer) {
        qi = EclipseMartialState.clampQi(newQi);
        comboStep = Math.max(0, Math.min(EclipseMartialState.COMBO_STEPS - 1, newComboStep));
        activeChargeTier = Math.max(0, Math.min(EclipseMartialState.MAX_QI_TIERS, newChargeTier));
        chargeProgress = Math.max(0, Math.min(100, newChargeProgress));
        cooldownRemainingTicks = Math.max(0, newCdRemaining);
        cooldownTotalTicks = Math.max(0, newCdTotal);
        dragonSlayerActive = newDragonSlayer;
    }

    public static void clear() {
        qi = 0;
        comboStep = 0;
        activeChargeTier = 0;
        chargeProgress = 0;
        cooldownRemainingTicks = 0;
        cooldownTotalTicks = 0;
        dragonSlayerActive = false;
    }

    public static int qi() { return qi; }
    public static int comboStep() { return comboStep; }
    public static int activeChargeTier() { return activeChargeTier; }
    public static int chargeProgress() { return chargeProgress; }
    public static int cooldownRemainingTicks() { return cooldownRemainingTicks; }
    public static int cooldownTotalTicks() { return cooldownTotalTicks; }
    public static boolean dragonSlayerActive() { return dragonSlayerActive; }
}
