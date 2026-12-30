package com.ember.duality.eclipse;

/**
 * Pure client-side mirror of the local player's Eclipse Blade martial state, updated exclusively
 * by {@link EclipseMartialSyncPacket} and cleared on client logout.
 *
 * <p>Kept free of Minecraft/Forge classes so headless tests can exercise it safely.
 */
public final class EclipseMartialClientState {

    private static volatile int qi;
    private static volatile int stance = EclipseMartialState.STANCE_SOLAR;
    private static volatile int comboStep;
    private static volatile boolean harmonyActive;
    private static volatile boolean dragonSlayerActive;
    private static volatile int chargeTicks;

    private EclipseMartialClientState() {}

    public static void update(int newQi, int newStance, int newComboStep,
                              boolean newHarmony, boolean newDragonSlayer, int newChargeTicks) {
        qi = EclipseMartialState.clampQi(newQi);
        stance = (newStance == EclipseMartialState.STANCE_LUNAR)
                ? EclipseMartialState.STANCE_LUNAR
                : EclipseMartialState.STANCE_SOLAR;
        comboStep = Math.max(0, Math.min(EclipseMartialState.COMBO_STEPS - 1, newComboStep));
        harmonyActive = newHarmony;
        dragonSlayerActive = newDragonSlayer;
        chargeTicks = Math.max(0, newChargeTicks);
    }

    public static void clear() {
        qi = 0;
        stance = EclipseMartialState.STANCE_SOLAR;
        comboStep = 0;
        harmonyActive = false;
        dragonSlayerActive = false;
        chargeTicks = 0;
    }

    public static int qi() { return qi; }
    public static int stance() { return stance; }
    public static int comboStep() { return comboStep; }
    public static boolean harmonyActive() { return harmonyActive; }
    public static boolean dragonSlayerActive() { return dragonSlayerActive; }
    public static int chargeTicks() { return chargeTicks; }
}
