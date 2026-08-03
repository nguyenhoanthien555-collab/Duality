package com.ember.duality.client.hud;

import net.minecraft.client.Minecraft;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Per-player client-side balance data. Thread-safe for multiplayer.
 * Uses Minecraft.getInstance().player to determine which player's data to access.
 */
public final class BalanceClientData {

    private static final Map<UUID, PlayerBalanceData> dataByPlayer = new ConcurrentHashMap<>();

    private static UUID currentPlayer() {
        var player = Minecraft.getInstance().player;
        return player != null ? player.getUUID() : null;
    }

    private static PlayerBalanceData get() {
        UUID pid = currentPlayer();
        if (pid == null) return DEFAULT;
        return dataByPlayer.computeIfAbsent(pid, k -> new PlayerBalanceData());
    }

    public static int getBalance() { return get().balance; }
    public static void setBalance(int b) { get().balance = b; }
    public static int getBalanceBreakTimer() { return get().balanceBreakTimer; }
    public static void setBalanceBreakTimer(int t) { get().balanceBreakTimer = t; }
    public static boolean isBalanceBreakActive() { return get().balanceBreakActive; }
    public static void setBalanceBreakActive(boolean a) { get().balanceBreakActive = a; }
    public static long getEquinoxCooldownEnd() { return get().equinoxCooldownEnd; }
    public static void setEquinoxCooldownEnd(long e) { get().equinoxCooldownEnd = e; }
    public static boolean isInCombat() { return get().inCombat; }
    public static void setInCombat(boolean c) { get().inCombat = c; }
    public static float getBreakEffectAlpha() { return get().breakEffectAlpha; }
    public static void triggerBreakEffect() { get().breakEffectAlpha = 1.0f; }
    public static void tickBreakEffect() {
        var d = get();
        if (d.breakEffectAlpha > 0) d.breakEffectAlpha = Math.max(0, d.breakEffectAlpha - 0.05f);
    }
    public static void clear(UUID pid) { dataByPlayer.remove(pid); }

    private static final PlayerBalanceData DEFAULT = new PlayerBalanceData();

    private static class PlayerBalanceData {
        int balance;
        int balanceBreakTimer;
        boolean balanceBreakActive;
        long equinoxCooldownEnd;
        boolean inCombat;
        float breakEffectAlpha;
    }
}
