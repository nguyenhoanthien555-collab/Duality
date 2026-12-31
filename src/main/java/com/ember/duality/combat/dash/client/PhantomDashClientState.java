package com.ember.duality.combat.dash.client;

/**
 * Pure client-side mirror of the local player's Phantom Flash Dash HUD state.
 */
public final class PhantomDashClientState {

    private static int charges = 1;
    private static int maxCharges = 1;
    private static int cooldownTicks = 0;
    private static int maxCooldownTicks = 0;
    private static boolean perfectFlashReady = false;
    private static long lastUpdateMs = 0L;

    private PhantomDashClientState() {}

    public static void update(int newCharges, int newMaxCharges,
                              int newCooldownTicks, int newMaxCooldownTicks,
                              boolean newPerfectFlashReady) {
        charges = Math.max(0, newCharges);
        maxCharges = Math.max(1, newMaxCharges);
        cooldownTicks = Math.max(0, newCooldownTicks);
        maxCooldownTicks = Math.max(0, newMaxCooldownTicks);
        perfectFlashReady = newPerfectFlashReady;
        lastUpdateMs = System.currentTimeMillis();
    }

    public static void clear() {
        charges = 1;
        maxCharges = 1;
        cooldownTicks = 0;
        maxCooldownTicks = 0;
        perfectFlashReady = false;
        lastUpdateMs = 0L;
    }

    public static int getCharges() {
        return charges;
    }

    public static int getMaxCharges() {
        return maxCharges;
    }

    public static boolean isPerfectFlashReady() {
        return perfectFlashReady;
    }

    public static long getLastUpdateMs() {
        return lastUpdateMs;
    }

    /** Returns smooth interpolated recharge progress in {@code [0.0, 1.0]} (1.0 when ready). */
    public static float getRechargeProgress() {
        if (charges >= maxCharges || cooldownTicks <= 0 || maxCooldownTicks <= 0) {
            return 1.0f;
        }
        float elapsedTicks = (System.currentTimeMillis() - lastUpdateMs) / 50.0f;
        float remaining = Math.max(0.0f, cooldownTicks - elapsedTicks);
        return Math.max(0.0f, Math.min(1.0f, 1.0f - (remaining / (float) maxCooldownTicks)));
    }

    public static boolean isRecharging() {
        return charges < maxCharges && getRechargeProgress() < 0.995f;
    }
}
