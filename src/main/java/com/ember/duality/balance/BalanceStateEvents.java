package com.ember.duality.balance;

import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.eventbus.api.Event;

/**
 * Balance system events following event-driven architecture.
 * BalanceManager posts these instead of directly calling RelicWhisper methods.
 */
public class BalanceStateEvents {

    /** Fired when player first enters Perfect Balance zone. */
    public static class PerfectBalanceFirst extends Event {
        private final ServerPlayer player;
        public PerfectBalanceFirst(ServerPlayer player) { this.player = player; }
        public ServerPlayer getPlayer() { return player; }
    }

    /** Fired when player enters Overload state (Light or Dark). */
    public static class Overload extends Event {
        private final ServerPlayer player;
        private final String zone;
        public Overload(ServerPlayer player, String zone) { this.player = player; this.zone = zone; }
        public ServerPlayer getPlayer() { return player; }
        public String getZone() { return zone; }
    }

    /** Fired when player executes Equinox Slash. */
    public static class EquinoxSlash extends Event {
        private final ServerPlayer player;
        public EquinoxSlash(ServerPlayer player) { this.player = player; }
        public ServerPlayer getPlayer() { return player; }
    }

    /** Fired when Balance Break triggers. */
    public static class BalanceBreak extends Event {
        private final ServerPlayer player;
        public BalanceBreak(ServerPlayer player) { this.player = player; }
        public ServerPlayer getPlayer() { return player; }
    }

    /**
     * Fired when a player switches their active state (Holy ↔ Unholy). Posted from
     * {@code BalanceManager.onStateSwitch} before the gauge delta is applied, for every switch —
     * not only relic holders. State switching is a defensive verb in the Arbiter fight (§7.2:
     * match the tell, halve the hit; D7: a switch ends Balance Inversion early), and the
     * systems that need to know cannot poll the capability.
     */
    public static class StateSwitched extends Event {
        private final ServerPlayer player;
        public StateSwitched(ServerPlayer player) { this.player = player; }
        public ServerPlayer getPlayer() { return player; }
    }
}
