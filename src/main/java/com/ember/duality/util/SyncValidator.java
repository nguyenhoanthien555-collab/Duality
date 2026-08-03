package com.ember.duality.util;

import com.ember.duality.Duality;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lightweight synchronization validator for multiplayer debugging.
 *
 * Tracks expected vs. received events per player to detect
 * desynchronization. Used only in DEBUG mode. Has zero overhead
 * when disabled.
 *
 * Usage:
 *   SyncValidator.expect(playerId, "BossSpawned");
 *   // ... later, on client ...
 *   SyncValidator.receive(playerId, "BossSpawned");
 */
public final class SyncValidator {

    private static final Map<UUID, PlayerSyncState> states = new ConcurrentHashMap<>();
    private static volatile boolean enabled;
    private static int totalExpected;
    private static int totalReceived;
    private static int totalMissed;

    private SyncValidator() {}

    public static void setEnabled(boolean e) { enabled = e; }
    public static boolean isEnabled() { return enabled; }

    /** Mark an event as expected for a player. */
    public static void expect(UUID playerId, String eventName) {
        if (!enabled) return;
        PlayerSyncState state = states.computeIfAbsent(playerId, k -> new PlayerSyncState());
        state.expected.compute(eventName, (k, v) -> (v == null) ? 1 : v + 1);
        totalExpected++;
    }

    /** Mark an event as received for a player. */
    public static void receive(UUID playerId, String eventName) {
        if (!enabled) return;
        PlayerSyncState state = states.computeIfAbsent(playerId, k -> new PlayerSyncState());
        state.received.compute(eventName, (k, v) -> (v == null) ? 1 : v + 1);
        totalReceived++;
    }

    /** Check for missed events and log discrepancies. */
    public static void verifyAndReset() {
        if (!enabled) return;

        for (Map.Entry<UUID, PlayerSyncState> e : states.entrySet()) {
            PlayerSyncState state = e.getValue();
            for (Map.Entry<String, Integer> exp : state.expected.entrySet()) {
                int rcv = state.received.getOrDefault(exp.getKey(), 0);
                if (rcv < exp.getValue()) {
                    int missed = exp.getValue() - rcv;
                    totalMissed += missed;
                    Duality.LOGGER.warn("[Sync] Player {} missed {} {} events (expected {} received {})",
                            e.getKey().toString().substring(0, 8),
                            missed, exp.getKey(), exp.getValue(), rcv);
                }
            }
        }

        if (totalMissed > 0) {
            Duality.LOGGER.warn("[Sync] Summary: {} expected, {} received, {} missed",
                    totalExpected, totalReceived, totalMissed);
        }

        states.clear();
        totalExpected = 0;
        totalReceived = 0;
        totalMissed = 0;
    }

    private static class PlayerSyncState {
        final Map<String, Integer> expected = new ConcurrentHashMap<>();
        final Map<String, Integer> received = new ConcurrentHashMap<>();
    }
}
